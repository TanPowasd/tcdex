package org.tp.tcdex.domain.element;

import net.minecraft.core.particles.ParticleOptions;
import net.minecraft.core.particles.ParticleTypes;
import net.minecraft.server.level.ServerLevel;
import net.minecraft.sounds.SoundEvent;
import net.minecraft.sounds.SoundEvents;
import net.minecraft.sounds.SoundSource;
import net.minecraft.world.effect.MobEffectInstance;
import net.minecraft.world.effect.MobEffects;
import net.minecraft.world.entity.LivingEntity;
import net.minecraft.world.entity.Mob;
import net.minecraft.world.entity.player.Player;
import net.minecraft.world.level.Level;
import net.minecraft.world.phys.Vec3;
import org.tp.tcdex.api.element.Element;
import org.tp.tcdex.api.element.Elements;
import org.tp.tcdex.domain.damage.DamageHelper;

import java.util.List;
import java.util.Map;
import java.util.concurrent.ConcurrentHashMap;

/**
 * 元素爆发效果注册中心（支持内置 7 系与附属 Mod / JSON 动态元素覆盖）。
 */
public final class ElementBurstRegistry {

    public static final float DEFAULT_RADIUS = 5.0f;

    @FunctionalInterface
    public interface BurstEffect {
        void execute(Level level, Player player, List<LivingEntity> targets, Element element);
    }

    private static final BurstEffect DEFAULT_BURST = (level, player, targets, element) -> {
        for (LivingEntity target : targets) {
            DamageHelper.derivedElementDamage(target, player, element, 10.0f);
        }
        play(level, player, ParticleTypes.FIREWORK, SoundEvents.GENERIC_EXPLODE, 30);
    };

    private static final Map<Element, BurstEffect> EFFECTS = new ConcurrentHashMap<>();

    static {
        registerDefaults();
    }

    private ElementBurstRegistry() {
    }

    public static void register(Element element, BurstEffect effect) {
        if (element != null && effect != null) {
            EFFECTS.put(element, effect);
        }
    }

    public static BurstEffect get(Element element) {
        return element == null ? DEFAULT_BURST : EFFECTS.getOrDefault(element, DEFAULT_BURST);
    }

    public static void execute(Level level, Player player, Element element) {
        if (level == null || player == null || element == null) {
            return;
        }
        List<LivingEntity> targets = level.getEntitiesOfClass(
                LivingEntity.class,
                player.getBoundingBox().inflate(DEFAULT_RADIUS),
                e -> e != player && e.isAlive() && !(e instanceof Player)
        );
        get(element).execute(level, player, targets, element);
    }

    private static void registerDefaults() {
        register(Elements.SOLAR, (level, player, targets, element) -> {
            for (LivingEntity t : targets) {
                DamageHelper.derivedElementDamage(t, player, element, 12.0f);
                t.setSecondsOnFire(5);
            }
            play(level, player, ParticleTypes.FLAME, SoundEvents.GENERIC_EXPLODE, 30);
        });

        register(Elements.ARC, (level, player, targets, element) -> {
            int count = 0;
            for (LivingEntity t : targets) {
                if (count >= 5) {
                    break;
                }
                DamageHelper.derivedElementDamage(t, player, element, 8.0f);
                t.addEffect(new MobEffectInstance(MobEffects.MOVEMENT_SLOWDOWN, 60, 2, false, true));
                count++;
            }
            play(level, player, ParticleTypes.ELECTRIC_SPARK, SoundEvents.LIGHTNING_BOLT_THUNDER, 30);
        });

        register(Elements.VOID, (level, player, targets, element) -> {
            for (LivingEntity t : targets) {
                DamageHelper.derivedElementDamage(t, player, element, 10.0f);
                t.addEffect(new MobEffectInstance(MobEffects.WEAKNESS, 100, 2, false, true));
            }
            play(level, player, ParticleTypes.SCULK_SOUL, SoundEvents.WITHER_HURT, 30);
        });

        register(Elements.STASIS, (level, player, targets, element) -> {
            for (LivingEntity t : targets) {
                t.addEffect(new MobEffectInstance(MobEffects.MOVEMENT_SLOWDOWN, 120, 6, false, true));
                t.addEffect(new MobEffectInstance(MobEffects.WEAKNESS, 120, 3, false, true));
                if (t instanceof Mob mob) {
                    mob.getNavigation().stop();
                }
            }
            play(level, player, ParticleTypes.SNOWFLAKE, SoundEvents.GLASS_BREAK, 30);
        });

        register(Elements.STRAND, (level, player, targets, element) -> {
            for (LivingEntity t : targets) {
                t.addEffect(new MobEffectInstance(MobEffects.MOVEMENT_SLOWDOWN, 100, 5, false, true));
                t.addEffect(new MobEffectInstance(MobEffects.WEAKNESS, 100, 2, false, true));
            }
            play(level, player, ParticleTypes.ENCHANT, SoundEvents.ENDERMAN_TELEPORT, 30);
        });

        register(Elements.SINKSTAR, (level, player, targets, element) -> {
            for (LivingEntity t : targets) {
                Vec3 delta = player.position().subtract(t.position());
                if (delta.lengthSqr() > 0.001) {
                    t.setDeltaMovement(t.getDeltaMovement().add(delta.normalize().scale(1.2)));
                    t.hurtMarked = true;
                }
                DamageHelper.derivedElementDamage(t, player, element, 8.0f);
            }
            play(level, player, ParticleTypes.END_ROD, SoundEvents.WITHER_BREAK_BLOCK, 30);
        });

        register(Elements.MISTFLOW, (level, player, targets, element) -> {
            for (LivingEntity t : targets) {
                t.addEffect(new MobEffectInstance(MobEffects.MOVEMENT_SLOWDOWN, 80, 3, false, true));
                t.addEffect(new MobEffectInstance(MobEffects.BLINDNESS, 80, 0, false, true));
            }
            play(level, player, ParticleTypes.CLOUD, SoundEvents.FIREWORK_ROCKET_LAUNCH, 30);
        });
    }

    private static void play(Level level, Player player, ParticleOptions particle, SoundEvent sound, int count) {
        level.playSound(null, player.getX(), player.getY(), player.getZ(), sound, SoundSource.PLAYERS, 1.0F, 1.0F);
        if (level instanceof ServerLevel serverLevel) {
            serverLevel.sendParticles(particle, player.getX(), player.getY() + 1.0, player.getZ(),
                    count, 0.5, 0.5, 0.5, 0.1);
        }
    }
}
