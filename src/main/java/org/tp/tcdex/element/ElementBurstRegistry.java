package org.tp.tcdex.element;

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

import java.util.List;
import java.util.Map;
import java.util.HashMap;

/**
 * 元素爆发注册表：替代 ElementEnergyManager 中的硬编码 switch。
 */
public final class ElementBurstRegistry {

    private static final Map<Element, ElementBurstEffect> EFFECTS = new HashMap<>();

    static {
        registerDefaults();
    }

    private ElementBurstRegistry() {
    }

    public static void register(Element type, ElementBurstEffect effect) {
        if (type != null && effect != null) {
            EFFECTS.put(type, effect);
        }
    }

    public static ElementBurstEffect get(Element type) {
        return EFFECTS.getOrDefault(type, new ElementBurstEffect() {
            @Override
            public void execute(Level level, Player player, List<LivingEntity> targets, Element element) {
                for (LivingEntity target : targets) {
                    target.hurt(player.damageSources().indirectMagic(player, null), 10.0f);
                }
                play(level, player, ParticleTypes.FIREWORK, SoundEvents.GENERIC_EXPLODE, 30);
            }
        });
    }

    public static void execute(Level level, Player player, Element element) {
        float radius = 5.0f;
        List<LivingEntity> targets = level.getEntitiesOfClass(LivingEntity.class,
                player.getBoundingBox().inflate(radius),
                e -> e != player && e.isAlive() && !(e instanceof Player));
        get(element).execute(level, player, targets, element);
    }

    private static void registerDefaults() {
        register(Elements.SOLAR, (level, player, targets, element) -> {
            for (LivingEntity t : targets) {
                t.hurt(player.damageSources().indirectMagic(player, null), 12.0f);
                t.setSecondsOnFire(5);
            }
            play(level, player, ParticleTypes.FLAME, SoundEvents.GENERIC_EXPLODE, 30);
        });

        register(Elements.ARC, (level, player, targets, element) -> {
            int count = 0;
            for (LivingEntity t : targets) {
                if (count >= 5) break;
                t.hurt(player.damageSources().indirectMagic(player, null), 8.0f);
                t.addEffect(new MobEffectInstance(MobEffects.MOVEMENT_SLOWDOWN, 60, 2, false, true));
                count++;
            }
            play(level, player, ParticleTypes.ELECTRIC_SPARK, SoundEvents.LIGHTNING_BOLT_THUNDER, 30);
        });

        register(Elements.VOID, (level, player, targets, element) -> {
            for (LivingEntity t : targets) {
                t.hurt(player.damageSources().indirectMagic(player, null), 10.0f);
                t.addEffect(new MobEffectInstance(MobEffects.WEAKNESS, 100, 2, false, true));
            }
            play(level, player, ParticleTypes.SCULK_SOUL, SoundEvents.WITHER_HURT, 30);
        });

        register(Elements.STASIS, (level, player, targets, element) -> {
            for (LivingEntity t : targets) {
                t.addEffect(new MobEffectInstance(MobEffects.MOVEMENT_SLOWDOWN, 120, 6, false, true));
                t.addEffect(new MobEffectInstance(MobEffects.WEAKNESS, 120, 3, false, true));
                if (t instanceof Mob mob) mob.getNavigation().stop();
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
                Vec3 toCenter = player.position().subtract(t.position()).normalize().scale(1.2);
                t.setDeltaMovement(t.getDeltaMovement().add(toCenter));
                t.hurtMarked = true;
                t.hurt(player.damageSources().indirectMagic(player, null), 8.0f);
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
        if (level instanceof ServerLevel server) {
            server.sendParticles(particle, player.getX(), player.getY() + 1.0, player.getZ(),
                    count, 0.5, 0.5, 0.5, 0.1);
        }
    }
}
