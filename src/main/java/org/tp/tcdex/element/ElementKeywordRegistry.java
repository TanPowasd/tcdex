package org.tp.tcdex.element;

import net.minecraft.core.particles.ParticleTypes;
import net.minecraft.server.level.ServerLevel;
import net.minecraft.sounds.SoundEvents;
import net.minecraft.sounds.SoundSource;
import net.minecraft.world.damagesource.DamageSource;
import net.minecraft.world.effect.MobEffectInstance;
import net.minecraft.world.effect.MobEffects;
import net.minecraft.world.entity.LivingEntity;
import net.minecraft.world.entity.Mob;
import net.minecraft.world.entity.player.Player;
import net.minecraft.world.level.Level;
import net.minecraft.world.phys.AABB;
import org.tp.tcdex.modifier.elemental.IElementalEntity;

import java.util.Map;
import java.util.HashMap;

/**
 * 元素关键词处理器注册表。
 */
public final class ElementKeywordRegistry {

    private static final float SHATTER_MULTIPLIER = 1.5f;
    private static final float WEAKEN_MULTIPLIER = 1.15f;
    private static final float SEVER_MULTIPLIER = 0.6f;

    private static final float VOLATILE_HEALTH_PERCENT = 0.1f;
    private static final float VOLATILE_RADIUS = 1.5f;
    private static final float JOLT_DAMAGE = 4.0f;
    private static final float JOLT_RADIUS = 2.5f;
    private static final int JOLT_TARGETS = 3;
    private static final float REFRACT_SPLASH_RATIO = 0.3f;
    private static final float REFRACT_RADIUS = 2.5f;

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
        return HANDLERS.getOrDefault(type, new ElementKeywordHandler() {
            @Override public float modifyHurt(ElementKeywordContext context) { return context.getAmount(); }
        });
    }

    private static void registerDefaults() {
        register(Elements.STASIS, context -> {
            if (IElementalEntity.of(context.getTarget()).getElementStacks(Elements.STASIS) >= 100) {
                return context.getAmount() * context.applyHookMultiplier(SHATTER_MULTIPLIER);
            }
            return context.getAmount();
        });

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
                if (IElementalEntity.of(target).getElementStacks(Elements.VOID) > 0) {
                    IElementalEntity.of(target).clearElementState(Elements.VOID);
                    float resistance = org.tp.tcdex.element.ElementManager.getResistance(target, Elements.VOID);
                    float percent = context.applyDamageModifier(VOLATILE_HEALTH_PERCENT);
                    float radius = context.applyRadiusModifier(VOLATILE_RADIUS);
                    float explosion = target.getMaxHealth() * percent * resistance;
                    explodeAround(target, explosion, radius);
                    return explosion * 0.5f;
                }
                return 0.0f;
            }
        });

        register(Elements.ARC, new ElementKeywordHandler() {
            @Override
            public float modifyHurt(ElementKeywordContext context) {
                return context.getAmount();
            }

            @Override
            public float onHurtEffect(ElementKeywordContext context) {
                LivingEntity target = context.getTarget();
                if (IElementalEntity.of(target).getElementStacks(Elements.ARC) > 0) {
                    IElementalEntity.of(target).clearElementState(Elements.ARC);
                    float damage = context.applyDamageModifier(JOLT_DAMAGE);
                    float radius = context.applyRadiusModifier(JOLT_RADIUS);
                    joltChain(target, damage, radius);
                }
                return 0.0f;
            }
        });

        register(Elements.PRISM, new ElementKeywordHandler() {
            @Override
            public float modifyHurt(ElementKeywordContext context) {
                return context.getAmount();
            }

            @Override
            public float onHurtEffect(ElementKeywordContext context) {
                LivingEntity target = context.getTarget();
                if (IElementalEntity.of(target).getElementStacks(Elements.PRISM) > 0) {
                    IElementalEntity.of(target).clearElementState(Elements.PRISM);
                    float ratio = context.applyDamageModifier(REFRACT_SPLASH_RATIO);
                    float radius = context.applyRadiusModifier(REFRACT_RADIUS);
                    float splash = context.getAmount() * ratio;
                    if (splash > 0.5f) {
                        refractAround(target, splash, radius);
                    }
                }
                return 0.0f;
            }
        });

        register(Elements.STRAND, context -> {
            if (context.getAttacker() != null
                    && IElementalEntity.of(context.getAttacker()).getElementStacks(Elements.STRAND) > 0) {
                return context.getAmount() * context.applyHookMultiplier(SEVER_MULTIPLIER);
            }
            return context.getAmount();
        });
    }

    private static void explodeAround(LivingEntity center, float damage, float radius) {
        Level level = center.level();
        DamageSource source = center.damageSources().indirectMagic(center, null);
        for (LivingEntity entity : level.getEntitiesOfClass(LivingEntity.class,
                center.getBoundingBox().inflate(radius),
                e -> e != center && e.isAlive() && !(e instanceof Player))) {
            entity.hurt(source, damage);
        }
        level.playSound(null, center.getX(), center.getY(), center.getZ(),
                SoundEvents.GENERIC_EXPLODE, SoundSource.HOSTILE, 0.6F, 1.2F);
        if (level instanceof ServerLevel serverLevel) {
            serverLevel.sendParticles(ParticleTypes.POOF, center.getX(), center.getY() + 0.5, center.getZ(),
                    10, 0.3, 0.3, 0.3, 0.02);
        }
    }

    private static void joltChain(LivingEntity center, float damage, float radius) {
        Level level = center.level();
        DamageSource source = center.damageSources().indirectMagic(center, null);
        int count = 0;
        for (LivingEntity entity : level.getEntitiesOfClass(LivingEntity.class,
                center.getBoundingBox().inflate(radius),
                e -> e != center && e.isAlive() && !(e instanceof Player))) {
            if (count >= JOLT_TARGETS) break;
            count++;
            entity.hurt(source, damage);
            entity.addEffect(new MobEffectInstance(MobEffects.BLINDNESS, 80, 0, false, true));
            if (entity instanceof Mob mob) mob.setTarget(null);
            if (level instanceof ServerLevel serverLevel) {
                serverLevel.sendParticles(ParticleTypes.ELECTRIC_SPARK,
                        entity.getX(), entity.getY() + 0.8, entity.getZ(),
                        6, 0.2, 0.2, 0.2, 0.05);
            }
        }
    }

    private static void refractAround(LivingEntity center, float damage, float radius) {
        Level level = center.level();
        DamageSource source = center.damageSources().indirectMagic(center, null);
        for (LivingEntity entity : level.getEntitiesOfClass(LivingEntity.class,
                center.getBoundingBox().inflate(radius),
                e -> e != center && e.isAlive() && !(e instanceof Player))) {
            entity.hurt(source, damage);
        }
        if (level instanceof ServerLevel serverLevel) {
            serverLevel.sendParticles(ParticleTypes.FIREWORK,
                    center.getX(), center.getY() + 0.5, center.getZ(),
                    8, 0.3, 0.3, 0.3, 0.02);
        }
    }
}
