package org.tp.tcdex.domain.progression;

import net.minecraft.world.entity.player.Player;
import net.minecraft.world.item.ItemStack;
import org.tp.tcdex.api.spi.ToolBridge;
import org.tp.tcdex.domain.artifact.ArtifactBonusService;
import org.tp.tcdex.domain.chain.ChainFinaleBuffService;
import org.tp.tcdex.state.player.PlayerCombatCapability;
import org.tp.tcdex.state.player.PlayerCombatProfile;

import javax.annotation.Nullable;

/**
 * 标量元素精通（Elemental Mastery）聚合与反应增益计算服务。
 */
public final class ScalarMasteryService {

    private ScalarMasteryService() {
    }

    public static int getBaseMastery(@Nullable Player player) {
        PlayerCombatProfile profile = PlayerCombatCapability.getOrNull(player);
        return profile == null ? 0 : profile.baseMastery();
    }

    public static void setBaseMastery(@Nullable Player player, int value) {
        PlayerCombatProfile profile = PlayerCombatCapability.getOrNull(player);
        if (profile != null) {
            profile.setBaseMastery(value);
        }
    }

    public static void addBaseMastery(@Nullable Player player, int delta) {
        PlayerCombatProfile profile = PlayerCombatCapability.getOrNull(player);
        if (profile != null) {
            profile.setBaseMastery(profile.baseMastery() + delta);
        }
    }

    public static int getTotalMastery(@Nullable Player player) {
        if (player == null) {
            return 0;
        }
        int total = getBaseMastery(player);
        if (ToolBridge.isActive()) {
            ToolBridge bridge = ToolBridge.get();
            for (ItemStack tool : bridge.allEquippedUsable(player)) {
                total += bridge.getToolElementalMastery(tool);
            }
        }
        total += Math.round(ArtifactBonusService.getTotalMastery(player));
        total += ChainFinaleBuffService.getBonusMastery(player);
        return Math.max(0, total);
    }

    public static float getReactionDamageMultiplier(@Nullable Player player) {
        return 1.0f + getTotalMastery(player) * 0.005f;
    }

    public static float getDurationMultiplier(@Nullable Player player) {
        return 1.0f + getTotalMastery(player) * 0.002f;
    }

    public static float getRadiusBonus(@Nullable Player player) {
        return getTotalMastery(player) * 0.01f;
    }

    public static float getCooldownMultiplier(@Nullable Player player) {
        return Math.max(0.2f, 1.0f - getTotalMastery(player) * 0.001f);
    }

    public static float getAuraCostMultiplier(@Nullable Player player) {
        return Math.max(0.1f, 1.0f - getTotalMastery(player) * 0.001f);
    }
}
