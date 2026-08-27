package org.tp.tcdex.event;

import net.minecraft.network.chat.Component;
import net.minecraft.world.damagesource.DamageSource;
import net.minecraft.world.entity.Entity;
import net.minecraft.world.entity.LivingEntity;
import net.minecraft.world.entity.player.Player;
import net.minecraft.world.entity.projectile.Projectile;
import net.minecraft.world.item.ItemStack;
import net.minecraftforge.event.entity.living.LivingHurtEvent;
import net.minecraftforge.eventbus.api.EventPriority;
import net.minecraftforge.eventbus.api.SubscribeEvent;
import net.minecraftforge.fml.common.Mod;
import org.tp.tcdex.Tcdex;
import org.tp.tcdex.affinity.ElementAffinityManager;
import org.tp.tcdex.api.TcdexChainRegistry;
import org.tp.tcdex.api.TcdexTools;
import org.tp.tcdex.artifact.ArtifactManager;
import org.tp.tcdex.chain.ElementActionType;
import org.tp.tcdex.chain.ElementCombatEvents;
import org.tp.tcdex.damage.ModDamageSources;
import org.tp.tcdex.debug.TcdexDebug;
import org.tp.tcdex.echo.ElementalEchoManager;
import org.tp.tcdex.element.Element;
import org.tp.tcdex.element.ElementManager;
import org.tp.tcdex.element.Elements;
import org.tp.tcdex.shield.ShieldPipeline;
import org.tp.tcdex.transcendence.TranscendenceManager;
import org.tp.tcdex.reaction.GenshinAmplify;
import org.tp.tcdex.weapon.PlayerAttackElement;

import javax.annotation.Nullable;
import java.util.Locale;

/**
 * 玩家攻击的伤害类型体系（命运2：动能武器 vs 元素武器 + 元素护盾破盾）。
 *
 * <p><b>动能 / 元素</b>：匠魂武器的攻击伤害有明确类型——无元素词条为<b>动能</b>伤害；
 * 打上元素词条后整体转化为对应<b>元素</b>伤害（数值 = 原伤害 × 元素抗性/弱点系数，
 * 伤害源区分死亡消息）。近战与远程均生效。</p>
 *
 * <p><b>元素护盾</b>：结算统一交给 {@link ShieldPipeline}——玩家路径、外部法术路径、
 * 棱镜盾路径共用同一条管线（此前是三份各自漂移的副本）。</p>
 *
 * <p><b>本轮关键修复</b>：
 * <ul>
 *   <li><b>只转化匠魂武器伤害</b>。旧实现把玩家的<b>任意</b>攻击（空手、原版剑、
 *       其他 mod 武器）都 cancel 掉再以 {@code tcdex:kinetic} 重新 hurt 一次。
 *       重新 hurt 会让所有其他 mod 的 {@code LivingHurtEvent} 处理器<b>再跑一遍</b>，
 *       它们的加成被应用两次；死亡消息也全部变成 TCDEX 动能。现在无匠魂武器时
 *       不改写伤害类型，只在需要时调整数值。</li>
 *   <li><b>玩家护盾不再被绕过</b>。转化后的伤害带 {@code tcdex:*} 类型，而
 *       {@code PlayerShieldEvents} 会跳过所有 TCDEX 伤害以防重复吸收——
 *       结果是玩家护盾对本 mod 自己的伤害完全无效。现在转化只在
 *       「攻击者是玩家、目标不是玩家」时发生，玩家受击路径不再产生 TCDEX 伤害，
 *       护盾照常吸收。</li>
 * </ul></p>
 */
@Mod.EventBusSubscriber(modid = Tcdex.MODID, bus = Mod.EventBusSubscriber.Bus.FORGE)
public class ElementalDamageEvents {

    /** 元素残响留存时长（tick） */
    private static final int ECHO_DURATION = 100;

    @SubscribeEvent(priority = EventPriority.HIGHEST)
    public static void onLivingHurt(LivingHurtEvent event) {
        LivingEntity target = event.getEntity();
        if (target.level().isClientSide || event.isCanceled()) {
            return;
        }
        // 已是 TCDEX 类型伤害 → 递归保护（含自身 DoT 与派生伤害）
        if (ModDamageSources.isTcdexDamage(event.getSource())) {
            return;
        }
        // 玩家对玩家不走武器元素转化（PvP 交由原版/其他 mod 结算，玩家护盾正常生效）
        if (target instanceof Player) {
            return;
        }

        Player player = resolveAttacker(event.getSource());
        if (player == null) {
            return;
        }

        // 超越激活：玩家全部攻击伤害倍率（含护盾磨损，近战远程统一）
        event.setAmount(TranscendenceManager.applyDamageMultiplier(player, event.getAmount()));

        // 解析手持武器的攻击元素（棱镜共鸣 > 元素充能 > 五项之力 > 动能）
        PlayerAttackElement.Resolved attack = PlayerAttackElement.resolve(player);
        Element element = attack.element();
        ItemStack toolStack = attack.tool();

        // 元素亲和：玩家对亲和元素的伤害加成
        if (element != null) {
            event.setAmount(event.getAmount() * ElementAffinityManager.getDamageMultiplier(player, element));

            // 连携系统：元素武器攻击计入玩家连携链
            ElementActionType chainAction = TcdexChainRegistry.resolveElementAction(
                    player, toolStack != null ? toolStack : player.getMainHandItem(), target, element);
            ElementCombatEvents.report(player, element,
                    chainAction != null ? chainAction : ElementActionType.MELEE, target);

            // 武器催化：元素攻击积累催化进度
            if (toolStack != null && TcdexTools.isAvailable()) {
                TcdexTools.bridge().addCatalystProgress(toolStack, 1);
            }

            // 元素残响：先引爆附近旧残响，再留下本次残响
            ElementalEchoManager.detonateNear(target.level(), target.blockPosition(), player);
            ElementalEchoManager.addEcho(target.level(), target.blockPosition(), element, ECHO_DURATION);
        }

        // ===== 元素护盾结算（优先于伤害类型转化） =====
        ShieldPipeline.Result shield = ShieldPipeline.resolve(target, element, event.getAmount(), player, toolStack);
        if (shield.hadShield()) {
            event.setCanceled(true);
            if (shield.broken()) {
                // 破盾那一击的溢出伤害以攻击类型继续结算到血量
                target.invulnerableTime = 0;
                target.hurt(attackSource(player, element), shield.overflow());
            }
            debugShield(player, target, element, shield);
            return;
        }

        // ===== 伤害数值修正 =====
        float amount = event.getAmount();
        float resistance = 1.0f;
        if (element != null) {
            resistance = ElementManager.getResistance(target, element);
            amount *= resistance;
            // 元素攻击 hook：工具词条可调整元素伤害
            amount = dispatchElementalDamage(toolStack, element, amount);
            // 圣遗物元素伤害加成
            amount *= 1.0f + ArtifactManager.getTotalElementDamageBonus(player);

            // 原神式增幅反应（共存式）：目标主附着满足方向对阈值时放大本次攻击并消耗部分附着；
            // 残留附着仍供同名 DAMAGE 反应触发。位置必须在最终金额前——否则增幅只影响后续 stat 不影响本击。
            amount *= GenshinAmplify.tryAmplify(target, element, player);
            // 五项之力：命中施加本次 roll 到的元素状态（走 ELEMENTAL_STATE_APPLY hook）
            if (attack.fiveForces() && toolStack != null && TcdexTools.isAvailable()) {
                TcdexTools.bridge().applyFiveForcesHitState(toolStack, player, target, element);
            }
        } else if (toolStack != null) {
            // 动能攻击 hook：动能武器词条可调整动能伤害
            amount = dispatchKineticDamage(toolStack, target, amount);
        }

        if (toolStack != null) {
            // 匠魂武器：改写为 TCDEX 伤害类型（元素/动能），死亡消息与抗性体系一致
            event.setCanceled(true);
            target.invulnerableTime = 0;
            target.hurt(attackSource(player, element), amount);
        } else {
            // 非匠魂武器（空手/原版/其他 mod）：只调整数值，保留原伤害源，
            // 避免 cancel+rehurt 让其他 mod 的伤害处理器重复生效
            event.setAmount(amount);
        }

        debugDamage(player, target, element, resistance, event.getAmount(), amount);
    }

    /** 找出攻击者：近战为玩家本人，远程为弹射物归属玩家 */
    @Nullable
    private static Player resolveAttacker(DamageSource source) {
        Entity direct = source.getDirectEntity();
        if (direct instanceof Player p) {
            return p;
        }
        if (direct instanceof Projectile projectile && projectile.getOwner() instanceof Player p) {
            return p;
        }
        return null;
    }

    /** 攻击伤害源：有元素词条 → 元素伤害；否则 → 动能伤害 */
    private static DamageSource attackSource(Player player, @Nullable Element element) {
        return element != null ? ModDamageSources.element(player, element) : ModDamageSources.kinetic(player);
    }

    // ===== Hook 派发 =====

    /** 元素攻击 hook：工具词条链式调整元素伤害 */
    private static float dispatchElementalDamage(@Nullable ItemStack tool, Element element, float amount) {
        if (tool == null || !TcdexTools.isAvailable()) {
            return amount;
        }
        return TcdexTools.bridge().modifyElementalDamage(tool, element, amount);
    }

    /** 动能攻击 hook：工具词条链式调整动能伤害 */
    private static float dispatchKineticDamage(@Nullable ItemStack tool, LivingEntity target, float amount) {
        if (tool == null || !TcdexTools.isAvailable()) {
            return amount;
        }
        return TcdexTools.bridge().modifyKineticDamage(tool, target, amount);
    }

    // ===== 兼容 API =====

    /**
     * 破盾演出（对外兼容入口）。
     *
     * @deprecated 直接使用 {@link ShieldPipeline#explodeOnBreak}
     */
    @Deprecated
    public static void shieldBreak(LivingEntity target, Element shieldElement, float baseDamage) {
        ShieldPipeline.explodeOnBreak(target, shieldElement, baseDamage, null);
    }

    /**
     * 破盾演出 + 破盾者赋能（对外兼容入口）。
     *
     * @deprecated 直接使用 {@link ShieldPipeline#explodeOnBreak}
     */
    @Deprecated
    public static void shieldBreak(LivingEntity target, Element shieldElement, float baseDamage,
                                   @Nullable Player breaker) {
        ShieldPipeline.explodeOnBreak(target, shieldElement, baseDamage, breaker);
    }

    // ===== 调试 =====

    private static void debugShield(Player player, LivingEntity target, @Nullable Element element,
                                    ShieldPipeline.Result result) {
        if (!TcdexDebug.isElementalEnabled()) {
            return;
        }
        player.sendSystemMessage(Component.literal(String.format(Locale.ROOT,
                "[元素调试] 护盾结算 | 目标: %s | 攻击元素: %s | %s | 溢出伤血: %.2f",
                target.getDisplayName().getString(),
                element != null ? element.getId() : "kinetic",
                result.broken() ? "破盾!" : "未破盾",
                result.overflow())));
    }

    private static void debugDamage(Player player, LivingEntity target, @Nullable Element element,
                                    float resistance, float original, float actual) {
        if (!TcdexDebug.isElementalEnabled()) {
            return;
        }
        player.sendSystemMessage(Component.literal(String.format(Locale.ROOT,
                "[元素调试] %s 攻击 %s | 类型: %s | 抗性: %.2f | 伤害: %.2f → %.2f",
                player.getDisplayName().getString(), target.getDisplayName().getString(),
                element != null ? element.getId() : "kinetic", resistance, original, actual)));
    }
}
