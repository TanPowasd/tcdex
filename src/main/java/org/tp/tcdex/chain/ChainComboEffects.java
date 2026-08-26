package org.tp.tcdex.chain;

import net.minecraft.network.chat.Component;
import net.minecraft.network.chat.TextColor;
import net.minecraft.world.effect.MobEffectInstance;
import net.minecraft.world.effect.MobEffects;
import net.minecraft.world.entity.LivingEntity;
import net.minecraft.world.entity.player.Player;
import net.minecraft.world.level.Level;
import net.minecraft.world.phys.AABB;
import net.minecraft.world.phys.Vec3;
import net.minecraftforge.network.PacketDistributor;
import org.tp.tcdex.element.Element;
import org.tp.tcdex.modifier.elemental.IElementalEntity;
import org.tp.tcdex.network.PacketHandler;
import org.tp.tcdex.network.WorldFloatingTextPacket;
import org.tp.tcdex.reaction.ReactionEffects;
import org.tp.tcdex.reaction.ReactionType;

import javax.annotation.Nullable;
import java.util.List;

/**
 * 连携组合专属效果执行器（二元组合 + 多元素组合）。
 *
 * <p>组合名反馈落在<b>引爆位置的世界空间</b>（浮动文字，借鉴原神的反馈位置学）；
 * 屏幕中央只保留档位名 / 终结名等宏观演出。</p>
 *
 * <p>伤害统一走 {@link ReactionEffects#damageAround}：派生元素伤害源
 * （不再引发新的元素反应）+ 结算后释放无敌帧（组合 AOE 不会把周围目标的
 * 无敌帧借走一整秒，导致玩家后续普攻被静默丢弃）。</p>
 */
public final class ChainComboEffects {

    /** 组合效果强度：终结技 vs 普通引爆 */
    private static final float FINISHER_MULTIPLIER = 1.2f;
    private static final float DETONATE_MULTIPLIER = 0.6f;
    /** 单次结算的组合数量上限（终结技更多） */
    private static final int MAX_COMBOS_FINISHER = 3;
    private static final int MAX_COMBOS_DETONATE = 2;
    private static final int MAX_MULTI_FINISHER = 2;
    private static final int MAX_MULTI_DETONATE = 1;
    /** 未配置半径时的兜底值 */
    private static final float DEFAULT_COMBO_RADIUS = 3.0f;
    private static final float DEFAULT_MULTI_RADIUS = 4.0f;
    /** 组合施加的元素印记层数/时长 */
    private static final float DIFFUSION_STACKS = 1.0f;
    private static final int DIFFUSION_DURATION = 100;
    /** 组合名浮动文字的可见半径（平方格） */
    private static final double TEXT_RANGE_SQR = 64.0 * 64.0;

    private ChainComboEffects() {
    }

    /**
     * 应用链上命中的全部连携组合效果。
     *
     * @param finisher 是否为终结技（效果更强、可命中更多组合）
     */
    public static void apply(Level level, Vec3 center, List<Element> elements,
                             @Nullable Player player, boolean finisher) {
        float multiplier = finisher ? FINISHER_MULTIPLIER : DETONATE_MULTIPLIER;

        // ===== 二元组合 =====
        int maxCombos = finisher ? MAX_COMBOS_FINISHER : MAX_COMBOS_DETONATE;
        int applied = 0;
        for (ComboEffect effect : ComboEffectRegistry.findFor(elements)) {
            if (applied >= maxCombos) {
                break;
            }
            if (applied == 0) {
                // 首个命中的组合 → 组合名浮动在引爆位置
                sendComboName(level, center, effect.nameCn(), mixColor(effect.first(), effect.second()));
            }
            applied++;
            applyEffect(level, center, player, effect.type(),
                    effect.radius() > 0 ? effect.radius() : DEFAULT_COMBO_RADIUS,
                    effect.damage() * multiplier, effect.duration(), effect.intensity(),
                    effect.first(), List.of(effect.first(), effect.second()));
        }

        // ===== 多元素组合（三元及以上） =====
        int maxMulti = finisher ? MAX_MULTI_FINISHER : MAX_MULTI_DETONATE;
        int multiApplied = 0;
        for (MultiComboEffect effect : MultiComboEffectRegistry.findFor(elements)) {
            if (multiApplied >= maxMulti) {
                break;
            }
            if (multiApplied == 0) {
                // 首个命中的多元素组合 → 组合名浮动在引爆位置（旧实现从不发送，
                // 14 个四元组合名全部是死字段，见审计 #14）
                sendComboName(level, center, effect.nameCn(),
                        effect.elements().isEmpty() ? 0xFFFFFFFF
                                : effect.elements().get(0).getColor());
            }
            multiApplied++;
            List<Element> comboElements = effect.elements();
            applyEffect(level, center, player, effect.type(),
                    effect.radius() > 0 ? effect.radius() : DEFAULT_MULTI_RADIUS,
                    effect.damage() * multiplier, effect.duration(), effect.intensity(),
                    comboElements.isEmpty() ? null : comboElements.get(0), comboElements);
        }
    }

    /**
     * 施加一条组合效果。
     *
     * @param damageElement 伤害归属元素（决定抗性与死亡消息）
     * @param stateElements 扩散时施加的元素印记集合
     */
    private static void applyEffect(Level level, Vec3 center, @Nullable Player player,
                                    ReactionType type, float radius, float damage,
                                    int duration, float intensity,
                                    @Nullable Element damageElement, List<Element> stateElements) {
        switch (type) {
            case DAMAGE -> damageArea(level, center, radius, damage, player, damageElement);
            case CONTROL -> forEachTarget(level, center, radius, target -> {
                target.addEffect(new MobEffectInstance(MobEffects.MOVEMENT_SLOWDOWN, duration, 2, false, true));
                target.addEffect(new MobEffectInstance(MobEffects.WEAKNESS, duration, 1, false, true));
            });
            case DIFFUSION -> forEachTarget(level, center, radius, target -> {
                for (Element element : stateElements) {
                    IElementalEntity.of(target).addElementState(element, DIFFUSION_STACKS, DIFFUSION_DURATION);
                }
            });
            case SHIELD -> selfEffect(player, MobEffects.ABSORPTION, duration, intensity);
            case AMPLIFY -> selfEffect(player, MobEffects.DAMAGE_BOOST, duration, intensity);
            default -> {
                // 其余反应类型（新星/净化/生机等）不作为连携组合效果出现
            }
        }
    }

    /** 范围伤害：派生元素伤害源 + 释放无敌帧 */
    private static void damageArea(Level level, Vec3 center, float radius, float damage,
                                   @Nullable Player player, @Nullable Element element) {
        if (damage <= 0) {
            return;
        }
        for (LivingEntity target : targets(level, center, radius)) {
            if (player != null && element != null) {
                ReactionEffects.damage(target, player, element, damage);
            } else {
                target.hurt(target.damageSources().magic(), damage);
                target.invulnerableTime = 0;
            }
        }
    }

    /** 对范围内所有非玩家目标执行操作 */
    private static void forEachTarget(Level level, Vec3 center, float radius,
                                      java.util.function.Consumer<LivingEntity> action) {
        targets(level, center, radius).forEach(action);
    }

    private static List<LivingEntity> targets(Level level, Vec3 center, float radius) {
        AABB box = new AABB(center, center).inflate(radius);
        return level.getEntitiesOfClass(LivingEntity.class, box, e -> e.isAlive() && !(e instanceof Player));
    }

    /** 自身增益（护盾/增幅）：intensity 折算为 amplifier */
    private static void selfEffect(@Nullable Player player, net.minecraft.world.effect.MobEffect effect,
                                   int duration, float intensity) {
        if (player == null || duration <= 0) {
            return;
        }
        player.addEffect(new MobEffectInstance(effect, duration,
                Math.max(0, (int) intensity - 1), false, true));
    }

    /** 组合名浮动文字（世界空间，附近玩家可见） */
    private static void sendComboName(Level level, Vec3 center, String name, int rgb) {
        Component text = Component.literal(name + "!")
                .withStyle(style -> style.withColor(TextColor.fromRgb(rgb)));
        PacketHandler.CHANNEL.send(PacketDistributor.NEAR.with(() ->
                        new PacketDistributor.TargetPoint(center.x, center.y, center.z,
                                TEXT_RANGE_SQR, level.dimension())),
                new WorldFloatingTextPacket(level.dimension(), center.x, center.y + 1.4, center.z, text));
    }

    /** 两元素显示色的均值混合（浮动文字用，纯 RGB） */
    private static int mixColor(Element a, Element b) {
        int ca = a.getColor();
        int cb = b.getColor();
        int r = (((ca >> 16) & 0xFF) + ((cb >> 16) & 0xFF)) / 2;
        int g = (((ca >> 8) & 0xFF) + ((cb >> 8) & 0xFF)) / 2;
        int bl = ((ca & 0xFF) + (cb & 0xFF)) / 2;
        return (r << 16) | (g << 8) | bl;
    }
}
