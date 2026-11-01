package org.tp.tcdex.domain.progression;

import net.minecraft.core.particles.ParticleTypes;
import net.minecraft.server.level.ServerLevel;
import net.minecraft.sounds.SoundEvents;
import net.minecraft.sounds.SoundSource;
import net.minecraft.world.entity.LivingEntity;
import net.minecraft.world.entity.player.Player;
import net.minecraft.world.level.Level;
import org.tp.tcdex.api.element.Element;
import org.tp.tcdex.api.element.ElementCategory;
import org.tp.tcdex.api.element.ElementRegistry;
import org.tp.tcdex.api.element.Elements;
import org.tp.tcdex.domain.chain.ChainFinaleBuffService;
import org.tp.tcdex.state.player.PlayerCombatCapability;
import org.tp.tcdex.state.player.PlayerCombatProfile;

import javax.annotation.Nullable;

/**
 * 超越（命运2 Prismatic 双能量槽爆发）基础玩家服务。
 */
public final class TranscendenceService {

    public static final float MAX_ENERGY = PlayerCombatProfile.MAX_TRANSCENDENCE;
    public static final float HIT_GAIN = 2.0f;
    public static final float HIT_GAIN_PRISM = 2.0f;
    public static final float HIT_GAIN_OTHER = 1.0f;
    public static final float KILL_GAIN = 8.0f;
    public static final float KILL_GAIN_PRISM = 4.0f;
    public static final float KILL_GAIN_OTHER = 2.0f;
    public static final int ACTIVE_DURATION = 200;
    public static final float DAMAGE_MULTIPLIER = 1.3f;
    public static final float STATE_MULTIPLIER = 2.0f;

    private TranscendenceService() {
    }

    public static float getLightEnergy(@Nullable Player player) {
        PlayerCombatProfile profile = PlayerCombatCapability.getOrNull(player);
        return profile == null ? 0.0f : profile.transLight();
    }

    public static float getDarkEnergy(@Nullable Player player) {
        PlayerCombatProfile profile = PlayerCombatCapability.getOrNull(player);
        return profile == null ? 0.0f : profile.transDark();
    }

    public static void setLightEnergy(@Nullable Player player, float value) {
        PlayerCombatProfile profile = PlayerCombatCapability.getOrNull(player);
        if (profile != null) {
            profile.setTransLight(value);
        }
    }

    public static void setDarkEnergy(@Nullable Player player, float value) {
        PlayerCombatProfile profile = PlayerCombatCapability.getOrNull(player);
        if (profile != null) {
            profile.setTransDark(value);
        }
    }

    public static boolean isActive(@Nullable Player player, long now) {
        PlayerCombatProfile profile = PlayerCombatCapability.getOrNull(player);
        return profile != null && profile.isTranscendenceActive(now);
    }

    public static int getActiveTicks(@Nullable Player player, long now) {
        PlayerCombatProfile profile = PlayerCombatCapability.getOrNull(player);
        return profile == null ? 0 : profile.transcendenceRemainingTicks(now);
    }

    public static boolean isReady(@Nullable Player player) {
        return getLightEnergy(player) >= MAX_ENERGY && getDarkEnergy(player) >= MAX_ENERGY;
    }

    public static void gainEnergy(@Nullable Player player, @Nullable Element attackElement,
                                  float elementGain, float prismGain, float otherGain) {
        PlayerCombatProfile profile = PlayerCombatCapability.getOrNull(player);
        if (profile == null) {
            return;
        }
        float finaleMult = ChainFinaleBuffService.getTranscendenceGainMultiplier(player);
        elementGain *= finaleMult;
        prismGain *= finaleMult;
        otherGain *= finaleMult;
        if (Elements.PRISM.equals(attackElement)) {
            if (prismGain > 0.0f) {
                profile.setTransLight(profile.transLight() + prismGain);
                profile.setTransDark(profile.transDark() + prismGain);
            }
        } else if (attackElement != null) {
            ElementCategory category = ElementRegistry.getCategory(attackElement);
            if (category == ElementCategory.LIGHT) {
                if (elementGain > 0.0f) {
                    profile.setTransLight(profile.transLight() + elementGain);
                }
            } else if (category == ElementCategory.DARK) {
                if (elementGain > 0.0f) {
                    profile.setTransDark(profile.transDark() + elementGain);
                }
            } else if (elementGain > 0.0f) {
                profile.setTransLight(profile.transLight() + elementGain * 0.5f);
                profile.setTransDark(profile.transDark() + elementGain * 0.5f);
            }
        } else if (otherGain > 0.0f) {
            profile.setTransLight(profile.transLight() + otherGain);
            profile.setTransDark(profile.transDark() + otherGain);
        }
    }

    public static void onPlayerAttackHit(@Nullable Player player, @Nullable Element element) {
        gainEnergy(player, element, HIT_GAIN, HIT_GAIN_PRISM, HIT_GAIN_OTHER);
    }

    public static void onPlayerKill(@Nullable Player player, @Nullable Element element) {
        gainEnergy(player, element, KILL_GAIN, KILL_GAIN_PRISM, KILL_GAIN_OTHER);
    }

    public static boolean tryActivate(@Nullable Player player, long now) {
        if (player == null || player.level().isClientSide) {
            return false;
        }
        PlayerCombatProfile profile = PlayerCombatCapability.getOrNull(player);
        if (profile == null || profile.isTranscendenceActive(now) || !isReady(player)) {
            return false;
        }
        profile.setTransActiveUntil(now + ACTIVE_DURATION);
        profile.setTransLight(0.0f);
        profile.setTransDark(0.0f);

        Level level = player.level();
        level.playSound(null, player.getX(), player.getY(), player.getZ(),
                SoundEvents.BEACON_ACTIVATE, SoundSource.PLAYERS, 0.9F, 1.2F);
        if (level instanceof ServerLevel serverLevel) {
            serverLevel.sendParticles(ParticleTypes.GLOW,
                    player.getX(), player.getY() + 1.5, player.getZ(), 30, 0.6, 0.6, 0.6, 0.05);
            serverLevel.sendParticles(ParticleTypes.SCULK_SOUL,
                    player.getX(), player.getY() + 1.5, player.getZ(), 30, 0.6, 0.6, 0.6, 0.05);
        }
        return true;
    }

    public static float applyDamageMultiplier(@Nullable LivingEntity attacker, float damage) {
        if (attacker instanceof Player player && isActive(player, player.level().getGameTime())) {
            return damage * DAMAGE_MULTIPLIER;
        }
        return damage;
    }

    public static float applyStateMultiplier(@Nullable LivingEntity attacker, float stacks) {
        if (attacker instanceof Player player && isActive(player, attacker.level().getGameTime())) {
            return stacks * STATE_MULTIPLIER;
        }
        return stacks;
    }
}
