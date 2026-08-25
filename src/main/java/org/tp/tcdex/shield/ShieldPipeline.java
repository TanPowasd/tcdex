package org.tp.tcdex.shield;

import net.minecraft.core.particles.ParticleTypes;
import net.minecraft.server.level.ServerLevel;
import net.minecraft.sounds.SoundEvents;
import net.minecraft.sounds.SoundSource;
import net.minecraft.world.damagesource.DamageSource;
import net.minecraft.world.entity.LivingEntity;
import net.minecraft.world.entity.player.Player;
import net.minecraft.world.item.ItemStack;
import net.minecraft.world.level.Level;
import org.tp.tcdex.affinity.AffinityResonanceManager;
import org.tp.tcdex.api.TcdexTools;
import org.tp.tcdex.chain.ElementActionType;
import org.tp.tcdex.chain.ElementCombatEvents;
import org.tp.tcdex.damage.ModDamageSources;
import org.tp.tcdex.element.Element;
import org.tp.tcdex.element.ElementManager;
import org.tp.tcdex.element.Elements;
import org.tp.tcdex.mastery.ElementMasteryManager;
import org.tp.tcdex.modifier.elemental.IElementalEntity;

import javax.annotation.Nullable;

/**
 * 怪物元素护盾结算的<b>唯一</b>实现。
 *
 * <p>此前同一套「效率换算 → 扣盾 → 破盾爆炸 → 溢出回灌 → 多层补盾」的逻辑被写了三份：
 * {@code ElementalDamageEvents.handleShield}、{@code ElementalDamageEvents.handlePrismShield}、
 * {@code ElementalShieldHelper.damageShield}，三者常量不同（破盾爆炸比例、棱镜匹配效率）、
 * 有的有除零保护有的没有、只有一份会重置棱镜脱战计时。任何数值调整都必然漏改一处。</p>
 *
 * <p>现在全部走 {@link #resolve}：玩家近战/远程路径与外部（法术、龙息、其他 mod）
 * 路径共用同一条管线，效率表、爆炸比例、层数补盾、溢出折算完全一致。</p>
 */
public final class ShieldPipeline {

    /** 棱镜攻击对任意元素护盾的匹配效率 */
    public static final float PRISM_MATCH_EFFICIENCY = 2.0f;
    /** 破盾爆炸伤害 = 目标最大生命 × 该比例 */
    public static final float BREAK_HEALTH_PERCENT = 0.1f;
    /** 破盾爆炸半径 */
    public static final float BREAK_RADIUS = 1.5f;
    /** 护盾量占最大生命的比例（生成分配与多层补盾共用） */
    public static final float SHIELD_HEALTH_PERCENT = 0.5f;
    /** 破盾时给目标施加的护盾元素状态层数与时长 */
    private static final float BREAK_STATE_STACKS = 50f;
    private static final int BREAK_STATE_DURATION = 100;
    /** 破盾者赋能时长（tick） */
    private static final int EMPOWER_DURATION = 120;

    private ShieldPipeline() {
    }

    /**
     * 护盾结算结果。
     *
     * @param hadShield 本次是否确实经过了护盾结算（false = 目标无盾，调用方按常规伤害处理）
     * @param broken    本次是否打穿护盾
     * @param overflow  折算回真实值的溢出伤害（应继续结算到血量；未打穿为 0）
     */
    public record Result(boolean hadShield, boolean broken, float overflow) {

        private static final Result NO_SHIELD = new Result(false, false, 0.0f);

        public static Result noShield() {
            return NO_SHIELD;
        }

        /** 护盾吸收了全部伤害（血量不受损） */
        public boolean absorbedAll() {
            return hadShield && !broken;
        }
    }

    /**
     * 结算一次针对元素护盾的伤害。
     *
     * @param target        受击目标
     * @param attackElement 攻击元素；null = 动能
     * @param amount        原始伤害（护甲减免前的事件数值）
     * @param attacker      攻击者，用于赋能/连携/经验；可为 null（环境伤害）
     * @param tool          攻击者手持的匠魂工具，用于破盾效率 / 破盾爆炸 hook；可为 null
     * @return 结算结果
     */
    public static Result resolve(LivingEntity target, @Nullable Element attackElement, float amount,
                                 @Nullable Player attacker, @Nullable ItemStack tool) {
        if (target.level().isClientSide || amount <= 0) {
            return Result.noShield();
        }
        IElementalEntity data = IElementalEntity.of(target);
        Element shieldElement = data.getShieldElement();
        if (shieldElement == null || data.getShieldAmount() <= 0) {
            return Result.noShield();
        }

        boolean prismShield = Elements.PRISM.equals(shieldElement);
        boolean prismAttack = Elements.PRISM.equals(attackElement);
        float efficiency = efficiency(shieldElement, attackElement, prismShield);
        efficiency = dispatchEfficiency(tool, shieldElement, attackElement, efficiency);
        if (attacker != null) {
            efficiency *= AffinityResonanceManager.getShieldEfficiencyMultiplier(attacker)
                    * ElementMasteryManager.getShieldEfficiencyMultiplier(attacker, shieldElement);
        }
        // 效率为 0 会让「溢出 / 效率」变成 Infinity（配置写 solar:arc=0 就能一击必杀任何带盾怪）
        efficiency = Math.max(0.01f, efficiency);

        // 棱镜盾：受击重置脱战回复计时
        if (prismShield) {
            data.markShieldHit(target.level().getGameTime());
        }

        // 棱镜伤害打穿棱镜盾 → 永久失效；其他情况保留元素，可脱战回满
        boolean permanent = !prismShield || prismAttack;
        float overflow = data.consumeShield(amount * efficiency, permanent);

        if (overflow <= 0) {
            playBlock(target);
            return new Result(true, false, 0.0f);
        }

        // ===== 破盾 =====
        if (attacker != null && attackElement != null) {
            ElementCombatEvents.report(attacker, attackElement, ElementActionType.SHIELD_BREAK, target);
        }
        float breakDamage = target.getMaxHealth() * BREAK_HEALTH_PERCENT;
        breakDamage = dispatchBreakExplosion(tool, target, shieldElement, breakDamage, attacker);
        explodeOnBreak(target, shieldElement, breakDamage, attacker);

        // 元素使徒：护盾层数 > 0 时立即生成下一层随机元素盾
        if (data.getShieldLayers() > 0) {
            data.setShieldLayers(data.getShieldLayers() - 1);
            data.setShield(ElementManager.rollShieldElement(target.getRandom()),
                    target.getMaxHealth() * SHIELD_HEALTH_PERCENT);
        }

        return new Result(true, true, overflow / efficiency);
    }

    /** 破盾效率：棱镜盾走 PrismShieldConfig，其余走可配置效率表；棱镜攻击固定匹配 */
    private static float efficiency(Element shieldElement, @Nullable Element attackElement, boolean prismShield) {
        if (prismShield) {
            if (Elements.PRISM.equals(attackElement)) {
                return PrismShieldConfig.getMatchEfficiency();
            }
            return attackElement == null
                    ? PrismShieldConfig.getKineticEfficiency()
                    : PrismShieldConfig.getElementEfficiency();
        }
        if (Elements.PRISM.equals(attackElement)) {
            return PRISM_MATCH_EFFICIENCY;
        }
        return ElementManager.getShieldEfficiency(shieldElement, attackElement);
    }

    /** 破盾效率 hook：元素攻击走 ELEMENTAL_ATTACK，动能攻击走 KINETIC_ATTACK */
    private static float dispatchEfficiency(@Nullable ItemStack tool, Element shieldElement,
                                            @Nullable Element attackElement, float efficiency) {
        if (tool == null || !TcdexTools.isAvailable()) {
            return efficiency;
        }
        var bridge = TcdexTools.bridge();
        return attackElement == null
                ? bridge.modifyKineticShieldEfficiency(tool, shieldElement, efficiency)
                : bridge.modifyShieldEfficiency(tool, shieldElement, efficiency);
    }

    /** 破盾 hook：调整爆炸伤害并触发破盾回调 */
    private static float dispatchBreakExplosion(@Nullable ItemStack tool, LivingEntity target,
                                                Element shieldElement, float damage, @Nullable Player attacker) {
        if (tool == null || !TcdexTools.isAvailable()) {
            return damage;
        }
        var bridge = TcdexTools.bridge();
        float adjusted = bridge.modifyBreakExplosion(tool, target, shieldElement, damage);
        bridge.onShieldBreak(tool, target, shieldElement, attacker);
        return adjusted;
    }

    /**
     * 破盾演出：AOE 爆炸（吃护盾元素抗性）+ 目标获得护盾元素状态 + 破盾者赋能。
     *
     * <p>爆炸只影响非玩家实体（命运2 语义：破盾爆炸不伤玩家）；
     * 使用派生元素伤害源并在结算后释放无敌帧，避免把周围目标的无敌帧借走一秒。</p>
     */
    public static void explodeOnBreak(LivingEntity target, Element shieldElement, float baseDamage,
                                      @Nullable Player breaker) {
        Level level = target.level();
        float damage = baseDamage * ElementManager.getResistance(target, shieldElement);
        DamageSource source = breaker != null
                ? ModDamageSources.derivedElement(breaker, shieldElement)
                : ModDamageSources.derivedElement(target, shieldElement);
        for (LivingEntity entity : level.getEntitiesOfClass(LivingEntity.class,
                target.getBoundingBox().inflate(BREAK_RADIUS),
                e -> e != target && e.isAlive() && !(e instanceof Player))) {
            entity.hurt(source, damage);
            entity.invulnerableTime = 0;
        }

        // 目标获得护盾元素状态（半层，可配合关键词联动）；动能无元素状态语义
        if (!Elements.KINETIC.equals(shieldElement)) {
            IElementalEntity.of(target).addElementState(shieldElement, BREAK_STATE_STACKS, BREAK_STATE_DURATION);
        }

        if (breaker != null) {
            ElementEmpowerment.applyShieldBreak(breaker, shieldElement, EMPOWER_DURATION);
            ElementMasteryManager.addXp(breaker, shieldElement, 12.0f);
        }

        level.playSound(null, target.getX(), target.getY(), target.getZ(),
                SoundEvents.GENERIC_EXPLODE, SoundSource.HOSTILE, 0.8F, 1.4F);
        if (level instanceof ServerLevel serverLevel) {
            serverLevel.sendParticles(ParticleTypes.EXPLOSION,
                    target.getX(), target.getY() + 0.5, target.getZ(), 8, 0.4, 0.4, 0.4, 0.02);
        }
    }

    /** 未打穿：护盾格挡反馈 */
    private static void playBlock(LivingEntity target) {
        target.level().playSound(null, target.getX(), target.getY(), target.getZ(),
                SoundEvents.SHIELD_BLOCK, SoundSource.HOSTILE, 0.8F, 1.2F);
    }
}
