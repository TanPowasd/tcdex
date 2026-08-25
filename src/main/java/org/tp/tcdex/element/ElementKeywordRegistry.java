package org.tp.tcdex.element;

import net.minecraft.core.particles.ParticleTypes;
import net.minecraft.server.level.ServerLevel;
import net.minecraft.sounds.SoundEvents;
import net.minecraft.sounds.SoundSource;
import net.minecraft.world.effect.MobEffectInstance;
import net.minecraft.world.effect.MobEffects;
import net.minecraft.world.entity.LivingEntity;
import net.minecraft.world.entity.Mob;
import net.minecraft.world.entity.player.Player;
import net.minecraft.world.level.Level;
import org.tp.tcdex.modifier.elemental.IElementalEntity;
import org.tp.tcdex.reaction.ReactionEffects;

import javax.annotation.Nullable;
import java.util.HashMap;
import java.util.Map;

/**
 * 元素关键词处理器注册表（命运2 关键词结算的唯一实现处）。
 *
 * <p>内置关键词：
 * <ul>
 *   <li><b>Shatter</b>（冰影）：冻结中受击伤害 ×1.5；</li>
 *   <li><b>Weaken</b>（虚空）：带虚空标记的目标受到的伤害 ×1.15；</li>
 *   <li><b>Volatile</b>（虚空）：受击引爆，AOE = 目标最大生命 ×10% × 抗性，自身承受一半；</li>
 *   <li><b>Jolt</b>（电能）：受击连锁最多 3 个目标并致盲；</li>
 *   <li><b>Refract</b>（棱镜）：受击把本击 30% 溅射到周围；</li>
 *   <li><b>Sever</b>（缚丝）：<b>攻击者</b>带缚丝标记时造成伤害 ×0.6。</li>
 * </ul></p>
 *
 * <p>所有 AOE 伤害经 {@link ReactionEffects}：使用派生元素伤害源（不再引发新反应）
 * 并在结算后释放无敌帧——旧实现用 {@code indirectMagic} 直接 hurt，
 * 会把周围一整片敌人的无敌帧借走一整秒，玩家普攻在那一秒内被静默丢弃。</p>
 */
public final class ElementKeywordRegistry {

    /** Shatter：冻结中受击增伤 */
    private static final float SHATTER_MULTIPLIER = 1.5f;
    /** Weaken：带虚空标记目标受到的伤害提升 */
    private static final float WEAKEN_MULTIPLIER = 1.15f;
    /** Sever：攻击者带缚丝标记时造成伤害削减 */
    private static final float SEVER_MULTIPLIER = 0.6f;

    /** Volatile：爆炸 = 目标最大生命 × 该比例 */
    private static final float VOLATILE_HEALTH_PERCENT = 0.1f;
    /** Volatile 爆炸半径 */
    private static final float VOLATILE_RADIUS = 1.5f;
    /** Volatile 自身承受比例 */
    private static final float VOLATILE_SELF_RATIO = 0.5f;
    /** Jolt 连锁伤害 / 半径 / 目标上限 */
    private static final float JOLT_DAMAGE = 4.0f;
    private static final float JOLT_RADIUS = 2.5f;
    private static final int JOLT_TARGETS = 3;
    /** Jolt 致盲时长（tick） */
    private static final int BLIND_DURATION = 80;
    /** Refract：溅射本击伤害的比例 / 半径 / 最小触发阈值 */
    private static final float REFRACT_SPLASH_RATIO = 0.3f;
    private static final float REFRACT_RADIUS = 2.5f;
    private static final float REFRACT_MIN_SPLASH = 0.5f;

    /** 默认处理器：不改伤害、无附加效果 */
    private static final ElementKeywordHandler DEFAULT = new ElementKeywordHandler() {
        @Override
        public float modifyHurt(ElementKeywordContext context) {
            return context.getAmount();
        }
    };

    private static final Map<Element, ElementKeywordHandler> HANDLERS = new HashMap<>();

    static {
        registerDefaults();
    }

    private ElementKeywordRegistry() {
    }

    public static void register(Element type, ElementKeywordHandler handler) {
        if (type != null && handler != null) {
            HANDLERS.put(type, handler);
        }
    }

    public static ElementKeywordHandler get(Element type) {
        return HANDLERS.getOrDefault(type, DEFAULT);
    }

    private static void registerDefaults() {
        // 冰影 Shatter：冻结（满层）中受击增伤
        register(Elements.STASIS, context -> {
            if (IElementalEntity.of(context.getTarget()).getElementStacks(Elements.STASIS)
                    >= org.tp.tcdex.modifier.elemental.ElementStatus.MAX_STACKS) {
                return context.getAmount() * context.applyHookMultiplier(SHATTER_MULTIPLIER);
            }
            return context.getAmount();
        });

        // 虚空 Weaken（增伤）+ Volatile（受击引爆）
        register(Elements.VOID, new ElementKeywordHandler() {
            @Override
            public float modifyHurt(ElementKeywordContext context) {
                if (IElementalEntity.of(context.getTarget()).getElementStacks(Elements.VOID) > 0) {
                    return context.getAmount() * context.applyHookMultiplier(WEAKEN_MULTIPLIER);
                }
                return context.getAmount();
            }

            @Override
            public float onHurtEffect(ElementKeywordContext context) {
                LivingEntity target = context.getTarget();
                IElementalEntity data = IElementalEntity.of(target);
                if (data.getElementStacks(Elements.VOID) <= 0) {
                    return 0.0f;
                }
                data.clearElementState(Elements.VOID);
                float resistance = ElementManager.getResistance(target, Elements.VOID);
                float percent = context.applyDamageModifier(VOLATILE_HEALTH_PERCENT);
                float radius = context.applyRadiusModifier(VOLATILE_RADIUS);
                float explosion = target.getMaxHealth() * percent * resistance;
                ReactionEffects.damageAround(target, context.getAttacker(), Elements.VOID, explosion, radius);
                playExplosion(target, ParticleTypes.POOF);
                // 返回值加回事件伤害：目标自身承受一半爆炸
                return explosion * VOLATILE_SELF_RATIO;
            }
        });

        // 电能 Jolt：受击连锁闪电 + 致盲
        register(Elements.ARC, new ElementKeywordHandler() {
            @Override
            public float modifyHurt(ElementKeywordContext context) {
                return context.getAmount();
            }

            @Override
            public float onHurtEffect(ElementKeywordContext context) {
                LivingEntity target = context.getTarget();
                IElementalEntity data = IElementalEntity.of(target);
                if (data.getElementStacks(Elements.ARC) <= 0) {
                    return 0.0f;
                }
                data.clearElementState(Elements.ARC);
                joltChain(target, context.getAttacker(),
                        context.applyDamageModifier(JOLT_DAMAGE),
                        context.applyRadiusModifier(JOLT_RADIUS));
                return 0.0f;
            }
        });

        // 棱镜 Refract：受击折射溅射
        register(Elements.PRISM, new ElementKeywordHandler() {
            @Override
            public float modifyHurt(ElementKeywordContext context) {
                return context.getAmount();
            }

            @Override
            public float onHurtEffect(ElementKeywordContext context) {
                LivingEntity target = context.getTarget();
                IElementalEntity data = IElementalEntity.of(target);
                if (data.getElementStacks(Elements.PRISM) <= 0) {
                    return 0.0f;
                }
                data.clearElementState(Elements.PRISM);
                float splash = context.getAmount() * context.applyDamageModifier(REFRACT_SPLASH_RATIO);
                if (splash > REFRACT_MIN_SPLASH) {
                    ReactionEffects.damageAround(target, context.getAttacker(), Elements.PRISM,
                            splash, context.applyRadiusModifier(REFRACT_RADIUS));
                    playExplosion(target, ParticleTypes.FIREWORK);
                }
                return 0.0f;
            }
        });

        // 缚丝 Sever：攻击者带缚丝标记时造成伤害削减
        register(Elements.STRAND, context -> {
            LivingEntity attacker = context.getAttacker();
            if (attacker != null && IElementalEntity.of(attacker).getElementStacks(Elements.STRAND) > 0) {
                return context.getAmount() * context.applyHookMultiplier(SEVER_MULTIPLIER);
            }
            return context.getAmount();
        });
    }

    /** Jolt 连锁：半径内最多 JOLT_TARGETS 个非玩家实体受电能伤害并致盲、丢失目标 */
    private static void joltChain(LivingEntity center, @Nullable LivingEntity attacker,
                                  float damage, float radius) {
        Level level = center.level();
        int count = 0;
        for (LivingEntity entity : level.getEntitiesOfClass(LivingEntity.class,
                center.getBoundingBox().inflate(radius),
                e -> e != center && e != attacker && e.isAlive() && !(e instanceof Player))) {
            if (count++ >= JOLT_TARGETS) {
                break;
            }
            ReactionEffects.damage(entity, attacker, Elements.ARC, damage);
            entity.addEffect(new MobEffectInstance(MobEffects.BLINDNESS, BLIND_DURATION, 0, false, true));
            if (entity instanceof Mob mob) {
                mob.setTarget(null);
            }
            if (level instanceof ServerLevel serverLevel) {
                serverLevel.sendParticles(ParticleTypes.ELECTRIC_SPARK,
                        entity.getX(), entity.getY() + 0.8, entity.getZ(), 6, 0.2, 0.2, 0.2, 0.05);
            }
        }
    }

    /** 关键词爆炸演出 */
    private static void playExplosion(LivingEntity center, net.minecraft.core.particles.ParticleOptions particle) {
        Level level = center.level();
        level.playSound(null, center.getX(), center.getY(), center.getZ(),
                SoundEvents.GENERIC_EXPLODE, SoundSource.HOSTILE, 0.6F, 1.2F);
        if (level instanceof ServerLevel serverLevel) {
            serverLevel.sendParticles(particle, center.getX(), center.getY() + 0.5, center.getZ(),
                    10, 0.3, 0.3, 0.3, 0.02);
        }
    }
}
