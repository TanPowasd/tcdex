package org.tp.tcdex.domain.shield;

import net.minecraft.world.damagesource.DamageSource;
import net.minecraft.world.entity.player.Player;
import org.tp.tcdex.api.spi.ToolBridge;
import org.tp.tcdex.core.config.ConfigSnapshot;
import org.tp.tcdex.domain.artifact.ArtifactBonusService;
import org.tp.tcdex.state.entity.ElementalEntityAccess;
import org.tp.tcdex.state.player.PlayerCombatCapability;
import org.tp.tcdex.state.player.PlayerCombatProfile;

/**
 * 命运2 风格玩家脱战回复护盾服务（状态与回复速率会话缓存均存于 {@link PlayerCombatProfile}）。
 */
public final class PlayerOvershieldService {

    private PlayerOvershieldService() {
    }

    public static boolean isEnabled() {
        return ConfigSnapshot.get().shields().player().enabled();
    }

    public static float getMaxShield(Player player) {
        ConfigSnapshot.PlayerShieldSettings cfg = ConfigSnapshot.get().shields().player();
        return player.getMaxHealth() * cfg.ratio() * (1.0f + ArtifactBonusService.getTotalShieldBonus(player));
    }

    public static float getShield(Player player) {
        PlayerCombatProfile profile = PlayerCombatCapability.getOrNull(player);
        return profile == null ? 0.0f : profile.overshield();
    }

    public static void setShield(Player player, float value) {
        PlayerCombatCapability.get(player).ifPresent(p -> p.setOvershield(value, getMaxShield(player)));
    }

    public static void markHurt(Player player, long now) {
        PlayerCombatCapability.get(player).ifPresent(p -> p.setLastHurtTick(now));
    }

    public static void markAttack(Player player, long now) {
        PlayerCombatCapability.get(player).ifPresent(p -> p.setLastAttackTick(now));
    }

    public static boolean isOutOfCombat(Player player, long now) {
        PlayerCombatProfile profile = PlayerCombatCapability.getOrNull(player);
        if (profile == null) {
            return true;
        }
        int delay = ConfigSnapshot.get().shields().player().regenDelayTicks();
        boolean hurtCleared = profile.lastHurtTick() == PlayerCombatProfile.NEVER_TICK
                || now - profile.lastHurtTick() > delay;
        boolean attackCleared = profile.lastAttackTick() == PlayerCombatProfile.NEVER_TICK
                || now - profile.lastAttackTick() > delay;
        return hurtCleared && attackCleared;
    }

    /**
     * 玩家受击扣盾与破盾词条 Hook 派发。
     *
     * @return 穿透护盾后仍需结算到生命的溢出伤害（&le; 0 表示完全格挡）
     */
    public static float handlePlayerHurt(Player target, DamageSource source, float amount, long now) {
        markHurt(target, now);
        if (!isEnabled()) {
            return amount;
        }
        PlayerCombatProfile profile = PlayerCombatCapability.getOrNull(target);
        if (profile == null || profile.overshield() <= 0.0f) {
            return amount;
        }

        float shieldBefore = profile.overshield();
        float absorbed = Math.min(shieldBefore, amount);
        if (ToolBridge.isActive()) {
            absorbed = ToolBridge.get().modifyAbsorbed(target, amount, absorbed);
        }
        float overflow = Math.max(0.0f, amount - absorbed);
        if (absorbed > 0.0f) {
            profile.setOvershield(shieldBefore - absorbed, getMaxShield(target));
        }

        if (profile.overshield() <= 0.0f && ToolBridge.isActive()) {
            ToolBridge bridge = ToolBridge.get();
            overflow = bridge.modifyBreakOverflow(target, source, overflow);
            bridge.onPlayerShieldBreak(target, source, overflow);
        }
        return overflow;
    }

    public static void tickRegen(Player player, long now) {
        if (!isEnabled()) {
            return;
        }
        PlayerCombatProfile profile = PlayerCombatCapability.getOrNull(player);
        if (profile == null) {
            return;
        }
        float maxShield = getMaxShield(player);
        if (profile.overshield() >= maxShield) {
            profile.setCachedShieldRegenRate(null);
            return;
        }
        if (isOutOfCombat(player, now)) {
            Float rate = profile.cachedShieldRegenRate();
            if (rate == null) {
                ConfigSnapshot.PlayerShieldSettings cfg = ConfigSnapshot.get().shields().player();
                float elemFactor = cfg.elementFactor() >= 1.0f
                        || ElementalEntityAccess.of(player).statesView().isEmpty()
                        ? 1.0f : cfg.elementFactor();
                float computed = cfg.regenRate() * elemFactor;
                if (ToolBridge.isActive()) {
                    computed = ToolBridge.get().modifyRegenRate(player, computed);
                }
                rate = computed;
                profile.setCachedShieldRegenRate(rate);
            }
            profile.setOvershield(profile.overshield() + rate, maxShield);
        } else {
            profile.setCachedShieldRegenRate(null);
        }
    }
}
