package org.tp.tcdex.domain.progression;

import net.minecraft.core.particles.ParticleOptions;
import net.minecraft.core.particles.ParticleTypes;
import net.minecraft.server.level.ServerLevel;
import net.minecraft.sounds.SoundEvent;
import net.minecraft.sounds.SoundEvents;
import net.minecraft.sounds.SoundSource;
import net.minecraft.world.effect.MobEffectInstance;
import net.minecraft.world.effect.MobEffects;
import net.minecraft.world.entity.LivingEntity;
import net.minecraft.world.entity.player.Player;
import net.minecraft.world.level.Level;
import org.tp.tcdex.api.element.Element;
import org.tp.tcdex.api.element.Elements;
import org.tp.tcdex.domain.artifact.ArtifactBonusService;
import org.tp.tcdex.domain.damage.DamageHelper;
import org.tp.tcdex.domain.element.ElementBurstRegistry;
import org.tp.tcdex.domain.element.ElementEmpowerment;
import org.tp.tcdex.domain.element.WeaponElementResolver;
import org.tp.tcdex.state.player.PlayerCombatCapability;
import org.tp.tcdex.state.player.PlayerCombatProfile;

import javax.annotation.Nullable;
import java.util.List;
import java.util.function.BiConsumer;

/**
 * 原神式元素能量、充能效率与元素爆发（含双满棱镜融合爆发）服务。
 */
public final class ElementEnergyService {

    public static final float MAX_ENERGY = PlayerCombatProfile.MAX_ENERGY;
    public static final float HIT_GAIN = 2.0f;
    public static final float KILL_GAIN = 8.0f;
    public static final float HURT_GAIN = 1.0f;
    public static final int BURST_DURATION = 100;
    public static final int BURST_COOLDOWN_TICKS = 40;

    private static final float PRISMATIC_RADIUS = 8.0f;
    private static final float PRISMATIC_DAMAGE = 20.0f;
    private static final int PRISMATIC_CONTROL_TICKS = 100;

    private static volatile BiConsumer<Player, Element> burstChainReporter = (p, e) -> {};

    private ElementEnergyService() {
    }

    public static void bindBurstChainReporter(BiConsumer<Player, Element> reporter) {
        burstChainReporter = reporter != null ? reporter : (p, e) -> {};
    }

    public static float getEnergy(@Nullable Player player) {
        PlayerCombatProfile profile = PlayerCombatCapability.getOrNull(player);
        return profile == null ? 0.0f : profile.elementEnergy();
    }

    public static void setEnergy(@Nullable Player player, float value) {
        PlayerCombatProfile profile = PlayerCombatCapability.getOrNull(player);
        if (profile != null) {
            profile.setElementEnergy(value);
        }
    }

    public static void addEnergy(@Nullable Player player, float amount) {
        if (player == null || Float.isNaN(amount) || amount == 0.0f) {
            return;
        }
        PlayerCombatProfile profile = PlayerCombatCapability.getOrNull(player);
        if (profile != null) {
            profile.setElementEnergy(profile.elementEnergy() + amount);
        }
    }

    public static float getBaseRechargeEfficiency(@Nullable Player player) {
        PlayerCombatProfile profile = PlayerCombatCapability.getOrNull(player);
        return profile == null ? 1.0f : profile.baseRechargeEfficiency();
    }

    public static float getRechargeEfficiency(@Nullable Player player) {
        if (player == null) {
            return 1.0f;
        }
        return getBaseRechargeEfficiency(player) + ArtifactBonusService.getTotalRechargeEfficiency(player);
    }

    public static void setRechargeEfficiency(@Nullable Player player, float value) {
        PlayerCombatProfile profile = PlayerCombatCapability.getOrNull(player);
        if (profile != null) {
            profile.setBaseRechargeEfficiency(value);
        }
    }

    public static void addRechargeEfficiency(@Nullable Player player, float delta) {
        PlayerCombatProfile profile = PlayerCombatCapability.getOrNull(player);
        if (profile != null) {
            profile.setBaseRechargeEfficiency(profile.baseRechargeEfficiency() + delta);
        }
    }

    public static void onPlayerAttack(@Nullable Player player, @Nullable Element element) {
        gain(player, element, HIT_GAIN, 3.0f);
    }

    public static void onPlayerKill(@Nullable Player player, @Nullable Element element) {
        gain(player, element, KILL_GAIN, 10.0f);
    }

    public static void onPlayerDamagedByElement(@Nullable Player player, @Nullable Element element) {
        gain(player, element, HURT_GAIN, 1.0f);
    }

    private static void gain(@Nullable Player player, @Nullable Element element, float baseGain, float xp) {
        if (player == null) {
            return;
        }
        PlayerCombatProfile profile = PlayerCombatCapability.getOrNull(player);
        if (profile != null && element != null) {
            profile.setLastElementId(element.id());
        }
        float gainAmount = baseGain
                * getRechargeEfficiency(player)
                * PersonalAffinityResonance.getEnergyGainMultiplier(player)
                * ElementMasteryTreeService.getEnergyGainMultiplier(player, element);
        addEnergy(player, gainAmount);
        ElementMasteryTreeService.addXp(player, element, xp);
    }

    @Nullable
    public static Element getCurrentElement(@Nullable Player player) {
        if (player == null) {
            return null;
        }
        PlayerCombatProfile profile = PlayerCombatCapability.getOrNull(player);
        String fallbackId = profile == null ? null : profile.lastElementId();
        return WeaponElementResolver.peekHeldElement(player, fallbackId);
    }

    public static boolean isBurstOnCooldown(@Nullable Player player, long now) {
        PlayerCombatProfile profile = PlayerCombatCapability.getOrNull(player);
        if (profile == null || profile.lastBurstTick() == PlayerCombatProfile.NEVER_TICK) {
            return false;
        }
        return now - profile.lastBurstTick() < BURST_COOLDOWN_TICKS;
    }

    public static boolean tryActivateBurst(@Nullable Player player, long now) {
        if (player == null || player.level().isClientSide) {
            return false;
        }
        PlayerCombatProfile profile = PlayerCombatCapability.getOrNull(player);
        if (profile == null || profile.elementEnergy() < MAX_ENERGY || isBurstOnCooldown(player, now)) {
            return false;
        }
        Element element = getCurrentElement(player);
        if (element == null) {
            return false;
        }
        profile.setLastBurstTick(now);

        if (TranscendenceService.isReady(player)) {
            TranscendenceService.tryActivate(player, now);
            profile.setElementEnergy(0.0f);
            burstChainReporter.accept(player, Elements.PRISM);
            applyPrismaticBurst(player);
            return true;
        }

        profile.setElementEnergy(0.0f);
        burstChainReporter.accept(player, element);
        ElementBurstRegistry.execute(player.level(), player, element);
        ElementMasteryTreeService.addXp(player, element, 15.0f);
        applyBurstEmpowerment(player, element);
        return true;
    }

    private static void applyPrismaticBurst(Player player) {
        Level level = player.level();
        List<LivingEntity> targets = level.getEntitiesOfClass(LivingEntity.class,
                player.getBoundingBox().inflate(PRISMATIC_RADIUS),
                e -> e != player && e.isAlive() && !(e instanceof Player));
        for (LivingEntity target : targets) {
            DamageHelper.derivedElementDamage(target, player, Elements.PRISM, PRISMATIC_DAMAGE);
            target.setSecondsOnFire(3);
            target.addEffect(new MobEffectInstance(MobEffects.MOVEMENT_SLOWDOWN, PRISMATIC_CONTROL_TICKS, 4, false, true));
            target.addEffect(new MobEffectInstance(MobEffects.WEAKNESS, PRISMATIC_CONTROL_TICKS, 2, false, true));
        }
        playBurst(player, ParticleTypes.FIREWORK, SoundEvents.DRAGON_FIREBALL_EXPLODE, 60);
        applyBurstEmpowerment(player, Elements.PRISM);
    }

    private static void applyBurstEmpowerment(Player player, Element element) {
        int duration = Math.round(BURST_DURATION * ElementMasteryTreeService.getBurstDurationMultiplier(player, element));
        ElementEmpowerment.applyBurst(player, element, duration);
    }

    private static void playBurst(Player player, ParticleOptions particle, SoundEvent sound, int count) {
        Level level = player.level();
        level.playSound(null, player.getX(), player.getY(), player.getZ(), sound, SoundSource.PLAYERS, 1.0F, 1.0F);
        if (level instanceof ServerLevel serverLevel) {
            serverLevel.sendParticles(particle, player.getX(), player.getY() + 1.0, player.getZ(),
                    count, 0.5, 0.5, 0.5, 0.1);
        }
    }
}
