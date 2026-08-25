package org.tp.tcdex.event;

import com.mojang.logging.LogUtils;
import net.minecraft.network.chat.Component;
import net.minecraft.server.level.ServerLevel;
import net.minecraft.world.entity.Entity;
import net.minecraft.world.entity.LivingEntity;
import net.minecraft.world.entity.player.Player;
import net.minecraft.world.entity.projectile.Projectile;
import net.minecraft.world.item.ItemStack;
import net.minecraft.world.level.Level;
import net.minecraftforge.event.entity.EntityJoinLevelEvent;
import net.minecraftforge.event.entity.living.LivingDeathEvent;
import net.minecraftforge.event.entity.living.LivingHurtEvent;
import net.minecraftforge.eventbus.api.EventPriority;
import net.minecraftforge.eventbus.api.SubscribeEvent;
import net.minecraftforge.fml.common.Mod;
import org.slf4j.Logger;
import org.tp.tcdex.Tcdex;
import org.tp.tcdex.api.TcdexTools;
import org.tp.tcdex.damage.ModDamageSources;
import org.tp.tcdex.debug.TcdexDebug;
import org.tp.tcdex.element.Element;
import org.tp.tcdex.element.ElementEffectRegistry;
import org.tp.tcdex.element.ElementKeywordContext;
import org.tp.tcdex.element.ElementKeywordRegistry;
import org.tp.tcdex.element.ElementManager;
import org.tp.tcdex.element.Elements;
import org.tp.tcdex.energy.ElementEnergyManager;
import org.tp.tcdex.modifier.elemental.IElementalEntity;
import org.tp.tcdex.reaction.ElementReactionEngine;
import org.tp.tcdex.shield.PrismShieldConfig;

import javax.annotation.Nullable;
import java.util.HashMap;
import java.util.Locale;
import java.util.Map;

/**
 * 元素状态联动事件：护盾分配、关键词结算、怪物元素攻击、棱镜盾减免、死亡清理。
 *
 * <p><b>关键词结算</b>本身全部位于 {@link ElementKeywordRegistry}——本类只负责
 * 从 Forge 事件构造上下文并按顺序调用（旧版在此类内保留了一整套
 * Volatile/Jolt/Refract 的私有副本与常量，与注册表实现重复且已成死代码）。</p>
 *
 * <p><b>派生伤害不参与关键词结算</b>：DoT（scorch）与反应/连携派生伤害若走关键词管线，
 * 会出现「灼烧被 Shatter 增伤 ×1.5」「灼烧被自己的 Sever 削减 ×0.6」
 * 「灼烧每跳引爆一次 Volatile」等自相干扰行为。</p>
 */
@Mod.EventBusSubscriber(modid = Tcdex.MODID, bus = Mod.EventBusSubscriber.Bus.FORGE)
public class ElementalStateEvents {

    private static final Logger LOGGER = LogUtils.getLogger();

    /** 护盾量占最大生命的比例 */
    private static final float SHIELD_HEALTH_PERCENT = 0.5f;
    /** 怪物元素攻击施加的层数缩放（怪物命中比玩家武器保守，标记型元素保底 1 层） */
    private static final float MONSTER_STACK_SCALE = 0.5f;
    /** 元素使徒（多层护盾）出现概率 */
    private static final float APOSTLE_CHANCE = 0.10f;
    /** 主导元素扫描半径（同元素聚群时该元素护盾权重翻倍） */
    private static final double DOMINANT_SCAN_RADIUS = 16.0;

    // ===== 护盾分配 =====

    /**
     * 怪物生成时分配元素护盾。
     * 分配链：黑名单（绝对无盾）→ 附属 mod 提供器 → 加权随机（周围主导元素权重翻倍）。
     */
    @SubscribeEvent
    public static void onEntityJoinLevel(EntityJoinLevelEvent event) {
        if (event.getLevel().isClientSide) {
            return;
        }
        if (!(event.getEntity() instanceof LivingEntity living) || !ElementManager.isMonster(living)) {
            return;
        }
        if (ElementManager.isShieldBlacklisted(living)) {
            return;
        }
        Element element = ElementManager.getProviderShieldElement(living);
        if (element == null) {
            Element dominant = getDominantNearbyElement(living, DOMINANT_SCAN_RADIUS);
            element = ElementManager.rollShieldElement(living.getRandom(), dominant);
        }
        if (element == null) {
            return;
        }
        IElementalEntity data = IElementalEntity.of(living);
        data.setShield(element, living.getMaxHealth() * SHIELD_HEALTH_PERCENT);
        // 元素使徒：小概率拥有多层护盾
        if (living.getRandom().nextFloat() < APOSTLE_CHANCE) {
            data.setShieldLayers(2 + living.getRandom().nextInt(2));
        }
        if (TcdexDebug.isElementalEnabled()) {
            LOGGER.info("[元素调试] {} 生成, 分配护盾: {} ({} 点)",
                    living.getType().getDescription().getString(), element.getId(),
                    living.getMaxHealth() * SHIELD_HEALTH_PERCENT);
        }
    }

    /**
     * 统计周围半径内数量最多的怪物护盾元素。
     *
     * <p>读取的是<b>护盾元素</b>而非攻击元素，且只统计已初始化护盾的实体——
     * 不会因为扫描本身给周围怪物触发懒加载护盾分配。</p>
     */
    @Nullable
    private static Element getDominantNearbyElement(LivingEntity self, double radius) {
        Map<Element, Integer> counts = new HashMap<>();
        for (LivingEntity other : self.level().getEntitiesOfClass(LivingEntity.class,
                self.getBoundingBox().inflate(radius),
                e -> e != self && e.isAlive() && !(e instanceof Player) && ElementManager.isMonster(e))) {
            Element element = IElementalEntity.of(other).getShieldElement();
            // 棱镜为 Boss 专属、水不进护盾池，不参与主导统计
            if (element != null && !Elements.PRISM.equals(element) && !Elements.TIDE.equals(element)) {
                counts.merge(element, 1, Integer::sum);
            }
        }
        Element best = null;
        int bestCount = 0;
        for (Map.Entry<Element, Integer> entry : counts.entrySet()) {
            if (entry.getValue() > bestCount) {
                best = entry.getKey();
                bestCount = entry.getValue();
            }
        }
        return best;
    }

    // ===== 关键词结算 =====

    /**
     * 命运2 关键词结算入口：Sever / Shatter / Weaken 改伤害，Volatile / Jolt / Refract 触发附加效果。
     */
    @SubscribeEvent(priority = EventPriority.HIGH)
    public static void onLivingHurt(LivingHurtEvent event) {
        LivingEntity target = event.getEntity();
        if (target.level().isClientSide || event.isCanceled()) {
            return;
        }
        // 派生伤害（DoT / 反应 / 连携）不参与关键词结算，避免自相干扰
        if (ModDamageSources.isDerivedDamage(event.getSource())) {
            return;
        }

        Entity sourceEntity = event.getSource().getEntity();
        Element attackElement = ModDamageSources.getElement(event.getSource());

        // 月蚀净化：带月标记的目标受到光能攻击时触发额外暗影伤害并清除月标记
        ElementEffectRegistry.get(Elements.MOON).onHurt(
                target, Elements.MOON, attackElement, event.getAmount(),
                sourceEntity instanceof LivingEntity living ? living : null);

        // 伤害修正类关键词：缚丝 Sever（攻击者侧）→ 冰影 Shatter → 虚空 Weaken
        float amount = event.getAmount();
        amount = ElementKeywordRegistry.get(Elements.STRAND)
                .modifyHurt(keywordContext(sourceEntity, target, Elements.STRAND, amount));
        amount = ElementKeywordRegistry.get(Elements.STASIS)
                .modifyHurt(keywordContext(sourceEntity, target, Elements.STASIS, amount));
        amount = ElementKeywordRegistry.get(Elements.VOID)
                .modifyHurt(keywordContext(sourceEntity, target, Elements.VOID, amount));

        // 附加效果类关键词：虚空 Volatile 的自伤回加到本击，电能 Jolt / 棱镜 Refract 只有外部效果
        amount += ElementKeywordRegistry.get(Elements.VOID)
                .onHurtEffect(keywordContext(sourceEntity, target, Elements.VOID, amount));
        ElementKeywordRegistry.get(Elements.ARC)
                .onHurtEffect(keywordContext(sourceEntity, target, Elements.ARC, amount));
        ElementKeywordRegistry.get(Elements.PRISM)
                .onHurtEffect(keywordContext(sourceEntity, target, Elements.PRISM, amount));

        event.setAmount(Math.max(0.0f, amount));
    }

    /** 构造关键词上下文（含匠魂 ELEMENTAL_KEYWORD hook 派发闭包） */
    private static ElementKeywordContext keywordContext(@Nullable Entity sourceEntity, LivingEntity target,
                                                        Element element, float amount) {
        ItemStack tool = findEventTool(sourceEntity, target);
        LivingEntity attacker = sourceEntity instanceof LivingEntity living ? living : null;
        return new ElementKeywordContext(target, attacker, tool, element, amount,
                base -> dispatchKeyword(tool, element, base, KeywordChannel.MULTIPLIER),
                base -> dispatchKeyword(tool, element, base, KeywordChannel.DAMAGE),
                base -> dispatchKeyword(tool, element, base, KeywordChannel.RADIUS));
    }

    /** 关键词 hook 的三个数值通道 */
    private enum KeywordChannel {
        MULTIPLIER, DAMAGE, RADIUS
    }

    /**
     * 关键词数值派发：把倍率/伤害/半径三份几乎相同的样板收敛为一处。
     */
    private static float dispatchKeyword(@Nullable ItemStack tool, Element keyword, float value,
                                         KeywordChannel channel) {
        if (tool == null || !TcdexTools.isAvailable()) {
            return value;
        }
        var bridge = TcdexTools.bridge();
        return switch (channel) {
            case MULTIPLIER -> bridge.modifyKeywordMultiplier(tool, keyword, value);
            case DAMAGE -> bridge.modifyKeywordDamage(tool, keyword, value);
            case RADIUS -> bridge.modifyKeywordRadius(tool, keyword, value);
        };
    }

    /**
     * 定位事件中玩家持有的匠魂工具（用于关键词 hook 派发）。
     *
     * <p>攻击者为玩家（或玩家弹射物）→ 攻击者的武器；否则被攻击目标为玩家 → 其武器
     * （Sever 反向结算）；都不是（怪物互殴等）→ null，使用默认值。</p>
     */
    @Nullable
    private static ItemStack findEventTool(@Nullable Entity sourceEntity, LivingEntity target) {
        Player player = null;
        if (sourceEntity instanceof Player p) {
            player = p;
        } else if (sourceEntity instanceof Projectile projectile && projectile.getOwner() instanceof Player p) {
            player = p;
        } else if (target instanceof Player p) {
            player = p;
        }
        return player == null ? null : TcdexTools.firstHeldUsable(player);
    }

    // ===== 怪物元素攻击 =====

    /**
     * 元素怪物：带元素护盾的怪物（攻击元素 = 护盾元素，同源）命中玩家时，
     * 按概率给玩家施加对应元素状态（灼烧/减速冻结/标记……）。
     *
     * <p>玩家元素状态由 PlayerStateSyncPacket 自动同步到 Buff HUD，
     * 关键词联动（Shatter / Volatile / Weaken / Jolt / Sever）对玩家照常生效。</p>
     */
    @SubscribeEvent(priority = EventPriority.HIGHEST)
    public static void onMonsterAttackPlayer(LivingHurtEvent event) {
        LivingEntity target = event.getEntity();
        Level level = target.level();
        if (level.isClientSide || !(target instanceof Player player) || !ElementManager.isAttackEnabled()) {
            return;
        }
        // 伤害来源：近战为怪物本人，远程为射出弹射物的怪物
        Entity causer = event.getSource().getEntity();
        if (!(causer instanceof LivingEntity attacker) || attacker instanceof Player) {
            return;
        }
        // 元素攻击与元素护盾同源；黑名单生物无护盾 → 无元素攻击
        if (ElementManager.isShieldBlacklisted(attacker)) {
            return;
        }
        Element element = IElementalEntity.of(attacker).getAttackElement();
        if (element == null) {
            return;
        }
        if (ElementManager.getAttackChance() < 1.0f
                && level.random.nextFloat() >= ElementManager.getAttackChance()) {
            return;
        }

        // 先尝试元素反应（消耗玩家身上已有附着），再施加本次附着
        ElementReactionEngine.tryTriggerReaction(target, element, attacker);

        float stacks = Math.max(1.0f, element.getStacksPerHit() * MONSTER_STACK_SCALE);
        IElementalEntity.of(target).addElementState(element, stacks, element.getStateDuration());

        // 玩家受到元素伤害时获得少量元素能量
        ElementEnergyManager.onPlayerDamagedByElement(player, element);

        if (level instanceof ServerLevel serverLevel) {
            serverLevel.sendParticles(element.getParticle(),
                    target.getX(), target.getY() + 1.0, target.getZ(), 12, 0.3, 0.3, 0.3, 0.1);
        }
        debugChat(target, String.format(Locale.ROOT,
                "[元素调试] 元素怪物 %s 命中 %s, 施加 %s 状态 (%.0f 层)",
                attacker.getDisplayName().getString(), target.getDisplayName().getString(),
                element.getId(), stacks));
    }

    // ===== 棱镜盾非玩家伤害路径 =====

    /**
     * 棱镜盾（凋灵 / 末影龙 Boss 专属）对非玩家伤害的减免。
     *
     * <ul>
     *   <li>玩家攻击由 {@code ElementalDamageEvents.handlePrismShield} 完全吸收
     *       （事件已取消，本处跳过）；</li>
     *   <li>非玩家伤害（环境 / DoT / 怪物互殴）：直接伤血，按动能 / 其他非棱镜比例减免。</li>
     * </ul>
     * 任何未取消的伤害都重置棱镜盾脱战计时。
     */
    @SubscribeEvent(priority = EventPriority.NORMAL)
    public static void onPrismShieldDamage(LivingHurtEvent event) {
        LivingEntity target = event.getEntity();
        Level level = target.level();
        if (level.isClientSide || event.isCanceled()) {
            return;
        }
        IElementalEntity data = IElementalEntity.of(target);
        if (!Elements.PRISM.equals(data.getShieldElement())) {
            return;
        }

        // 任何伤害都重置脱战计时（含盾值 0 期间——回复中被打也应中断回复）
        data.markShieldHit(level.getGameTime());

        if (data.getShieldAmount() <= 0) {
            return; // 盾已破且未回复：正常伤血
        }
        if (event.getSource().is(ModDamageSources.PRISM_DAMAGE_TYPE)) {
            return; // 棱镜伤害不减免（匹配破盾结算）
        }

        float original = event.getAmount();
        float reduction = event.getSource().is(ModDamageSources.KINETIC_DAMAGE_TYPE)
                ? PrismShieldConfig.getKineticReduction()
                : PrismShieldConfig.getElementReduction();
        event.setAmount(original * reduction);
        debugChat(event.getSource().getEntity(), String.format(Locale.ROOT,
                "[元素调试] 棱镜盾: %s 减免 %.0f%% (%.2f → %.2f)",
                target.getDisplayName().getString(), (1.0f - reduction) * 100.0f,
                original, event.getAmount()));
    }

    // ===== 死亡清理 =====

    /**
     * 目标死亡时清理元素状态（避免残留到实体复用/掉落结算）。
     *
     * <p>优先级为 {@code LOWEST} 且此处<b>只清元素状态</b>：击杀相关的状态读取
     * （吞噬、Amplified 等）同样在 LOWEST，两者顺序不确定，因此那些系统改为
     * 在自己的处理器里直接读取，不依赖本处清理时机。</p>
     */
    @SubscribeEvent(priority = EventPriority.LOWEST)
    public static void onLivingDeath(LivingDeathEvent event) {
        LivingEntity entity = event.getEntity();
        if (!entity.level().isClientSide) {
            IElementalEntity.of(entity).getAllElementStates().clear();
        }
    }

    /** 调试输出：发送给攻击者（玩家），同时写服务端日志 */
    private static void debugChat(@Nullable Entity source, String message) {
        if (!TcdexDebug.isElementalEnabled()) {
            return;
        }
        LOGGER.info(message);
        if (source instanceof Player player) {
            player.sendSystemMessage(Component.literal(message));
        }
    }
}
