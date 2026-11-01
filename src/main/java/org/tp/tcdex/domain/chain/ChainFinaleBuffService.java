package org.tp.tcdex.domain.chain;

import net.minecraft.server.level.ServerLevel;
import net.minecraft.world.entity.LivingEntity;
import net.minecraft.world.entity.player.Player;
import org.tp.tcdex.api.chain.ChordArchetype;
import org.tp.tcdex.api.element.Element;
import org.tp.tcdex.domain.damage.DamageHelper;
import org.tp.tcdex.state.entity.ElementalEntityAccess;
import org.tp.tcdex.state.player.PlayerCombatCapability;
import org.tp.tcdex.state.player.PlayerCombatProfile;

import javax.annotation.Nullable;

/**
 * 连携释放后的「终章余韵」（Finale Buff）战斗增益与尾音协奏追击服务。
 */
public final class ChainFinaleBuffService {

    private ChainFinaleBuffService() {
    }

    public static boolean isActive(@Nullable Player player) {
        PlayerCombatProfile profile = PlayerCombatCapability.getOrNull(player);
        return profile != null && profile.hasActiveFinaleBuff();
    }

    public static float getDamageDealtMultiplier(@Nullable Player player, @Nullable Element attackElement) {
        PlayerCombatProfile profile = PlayerCombatCapability.getOrNull(player);
        if (profile == null || !profile.hasActiveFinaleBuff()) {
            return 1.0f;
        }
        ChordArchetype archetype = profile.finaleArchetype();
        if (archetype == null) {
            return 1.0f;
        }
        int stage = profile.finaleStage();
        return switch (archetype) {
            case MONOCHROME_ARIA -> {
                Element lead = profile.finaleLeadElement();
                if (attackElement != null && attackElement.equals(lead)) {
                    yield stage >= 4 ? 1.35f : (stage == 3 ? 1.30f : 1.25f);
                }
                yield 1.08f;
            }
            case DUAL_DUET -> 1.12f;
            case TWILIGHT_ECLIPSE -> stage >= 4 ? 1.25f : 1.20f;
            case TRIAD_SYMPHONY -> stage >= 4 ? 1.25f : 1.22f;
            case OMNI_FINALE -> 1.30f;
        };
    }

    public static int getBonusMastery(@Nullable Player player) {
        PlayerCombatProfile profile = PlayerCombatCapability.getOrNull(player);
        if (profile == null || !profile.hasActiveFinaleBuff()) {
            return 0;
        }
        ChordArchetype archetype = profile.finaleArchetype();
        if (archetype == null) {
            return 0;
        }
        int stage = profile.finaleStage();
        return switch (archetype) {
            case DUAL_DUET -> stage >= 4 ? 100 : (stage == 3 ? 80 : 60);
            case TRIAD_SYMPHONY -> stage >= 4 ? 100 : 80;
            case OMNI_FINALE -> 120;
            default -> 0;
        };
    }

    public static float getShieldEfficiencyMultiplier(@Nullable Player player) {
        PlayerCombatProfile profile = PlayerCombatCapability.getOrNull(player);
        if (profile == null || !profile.hasActiveFinaleBuff()) {
            return 1.0f;
        }
        ChordArchetype archetype = profile.finaleArchetype();
        if (archetype == ChordArchetype.TWILIGHT_ECLIPSE) {
            return 1.35f;
        }
        if (archetype == ChordArchetype.OMNI_FINALE) {
            return 1.20f;
        }
        return 1.0f;
    }

    public static float getImbalanceMultiplier(@Nullable Player player) {
        PlayerCombatProfile profile = PlayerCombatCapability.getOrNull(player);
        if (profile == null || !profile.hasActiveFinaleBuff()) {
            return 1.0f;
        }
        ChordArchetype archetype = profile.finaleArchetype();
        if (archetype == null) {
            return 1.0f;
        }
        return switch (archetype) {
            case MONOCHROME_ARIA -> 1.35f;
            case TWILIGHT_ECLIPSE -> 1.15f;
            case OMNI_FINALE -> 1.25f;
            default -> 1.0f;
        };
    }

    public static float getTranscendenceGainMultiplier(@Nullable Player player) {
        PlayerCombatProfile profile = PlayerCombatCapability.getOrNull(player);
        if (profile == null || !profile.hasActiveFinaleBuff()) {
            return 1.0f;
        }
        ChordArchetype archetype = profile.finaleArchetype();
        if (archetype == ChordArchetype.TWILIGHT_ECLIPSE) {
            return 1.60f;
        }
        if (archetype == ChordArchetype.OMNI_FINALE) {
            return 1.40f;
        }
        return 1.0f;
    }

    public static float getReactionCooldownMultiplier(@Nullable Player player) {
        PlayerCombatProfile profile = PlayerCombatCapability.getOrNull(player);
        if (profile == null || !profile.hasActiveFinaleBuff()) {
            return 1.0f;
        }
        ChordArchetype archetype = profile.finaleArchetype();
        if (archetype == ChordArchetype.OMNI_FINALE) {
            return 0.75f;
        }
        if (archetype == ChordArchetype.DUAL_DUET) {
            return 0.85f;
        }
        return 1.0f;
    }

    /**
     * 当玩家处于双色交响 / 三彩协奏 / 万象终章余韵中时，一手武器命中额外附带尾音元素协奏追击。
     */
    public static void tryTriggerEchoPursuit(@Nullable Player player, @Nullable LivingEntity target, float dealtDamage) {
        if (player == null || target == null || target == player
                || target instanceof Player || !target.isAlive()
                || player.level().isClientSide || dealtDamage <= 0.0f) {
            return;
        }
        PlayerCombatProfile profile = PlayerCombatCapability.getOrNull(player);
        if (profile == null || !profile.hasActiveFinaleBuff()) {
            return;
        }
        ChordArchetype archetype = profile.finaleArchetype();
        Element coda = profile.finaleCodaElement();
        if (archetype == null || coda == null) {
            return;
        }

        float ratio = switch (archetype) {
            case DUAL_DUET -> 0.25f;
            case TRIAD_SYMPHONY -> 0.20f;
            case OMNI_FINALE -> 0.30f;
            default -> 0.0f;
        };
        if (ratio <= 0.0f) {
            return;
        }

        long now = player.level().getGameTime();
        if (profile.lastPursuitTick() == now) {
            return;
        }
        profile.setLastPursuitTick(now);

        float pursuitDamage = Math.max(1.0f, dealtDamage * ratio);
        DamageHelper.derivedElementDamage(target, player, coda, pursuitDamage);
        ElementalEntityAccess.of(target).addElementState(coda, 0.8f, 60);
        if (player.level() instanceof ServerLevel serverLevel) {
            serverLevel.sendParticles(coda.particle(),
                    target.getX(), target.getY() + target.getBbHeight() * 0.6, target.getZ(),
                    6, 0.25, 0.25, 0.25, 0.04);
        }
    }
}
