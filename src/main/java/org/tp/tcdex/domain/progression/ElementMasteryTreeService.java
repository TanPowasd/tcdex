package org.tp.tcdex.domain.progression;

import net.minecraft.core.particles.ParticleTypes;
import net.minecraft.server.level.ServerLevel;
import net.minecraft.sounds.SoundEvents;
import net.minecraft.sounds.SoundSource;
import net.minecraft.world.entity.player.Player;
import org.tp.tcdex.api.element.Element;
import org.tp.tcdex.state.player.PlayerCombatCapability;
import org.tp.tcdex.state.player.PlayerCombatProfile;

import javax.annotation.Nullable;
import java.util.List;
import java.util.Set;

/**
 * 玩家元素精通树经验、节点解锁与被动倍率聚合服务。
 */
public final class ElementMasteryTreeService {

    private ElementMasteryTreeService() {
    }

    public static float getXp(@Nullable Player player, @Nullable Element element) {
        if (player == null || element == null) {
            return 0.0f;
        }
        PlayerCombatProfile profile = PlayerCombatCapability.getOrNull(player);
        return profile == null ? 0.0f : profile.getMasteryXp(element);
    }

    public static void setXp(@Nullable Player player, @Nullable Element element, float xp) {
        if (player == null || element == null) {
            return;
        }
        PlayerCombatProfile profile = PlayerCombatCapability.getOrNull(player);
        if (profile != null) {
            profile.setMasteryXp(element, xp);
        }
    }

    public static void addXp(@Nullable Player player, @Nullable Element element, float amount) {
        if (player == null || element == null || amount <= 0.0f || Float.isNaN(amount)) {
            return;
        }
        PlayerCombatProfile profile = PlayerCombatCapability.getOrNull(player);
        if (profile != null) {
            profile.setMasteryXp(element, profile.getMasteryXp(element) + amount);
        }
    }

    public static Set<String> getUnlockedNodes(@Nullable Player player, @Nullable Element element) {
        if (player == null || element == null) {
            return Set.of();
        }
        PlayerCombatProfile profile = PlayerCombatCapability.getOrNull(player);
        return profile == null ? Set.of() : profile.getUnlockedNodes(element);
    }

    public static boolean isUnlocked(@Nullable Player player, @Nullable Element element, @Nullable String nodeId) {
        return nodeId != null && getUnlockedNodes(player, element).contains(nodeId);
    }

    public static float getTreeProgress(@Nullable Player player, @Nullable Element element) {
        List<ElementMasteryNode> tree = ElementMasteryTreeRegistry.getTree(element);
        if (tree.isEmpty()) {
            return 0.0f;
        }
        return Math.min(1.0f, getUnlockedNodes(player, element).size() / (float) tree.size());
    }

    public static boolean unlockNode(@Nullable Player player, @Nullable Element element, @Nullable String nodeId) {
        if (player == null || element == null || nodeId == null || nodeId.isBlank()) {
            return false;
        }
        PlayerCombatProfile profile = PlayerCombatCapability.getOrNull(player);
        if (profile == null || profile.getUnlockedNodes(element).contains(nodeId.trim())) {
            return false;
        }
        ElementMasteryNode node = ElementMasteryTreeRegistry.getNode(element, nodeId.trim());
        if (node == null) {
            return false;
        }
        float currentXp = profile.getMasteryXp(element);
        if (currentXp < node.xpCost()) {
            return false;
        }
        profile.setMasteryXp(element, currentXp - node.xpCost());
        profile.addUnlockedNode(element, node.id());
        playUnlockEffect(player, element);
        return true;
    }

    public static void resetTree(@Nullable Player player, @Nullable Element element) {
        PlayerCombatProfile profile = PlayerCombatCapability.getOrNull(player);
        if (profile != null && element != null) {
            profile.resetMasteryTree(element);
        }
    }

    public static void playUnlockEffect(@Nullable Player player, @Nullable Element element) {
        if (player == null || element == null || player.level().isClientSide) {
            return;
        }
        if (player.level() instanceof ServerLevel serverLevel) {
            serverLevel.sendParticles(ParticleTypes.ENCHANT,
                    player.getX(), player.getY() + 1.0, player.getZ(),
                    24, 0.4, 0.5, 0.4, 0.05);
            serverLevel.playSound(null, player.getX(), player.getY(), player.getZ(),
                    SoundEvents.ENCHANTMENT_TABLE_USE, SoundSource.PLAYERS, 0.8F, 1.1F);
        }
    }

    public static float getBonus(@Nullable Player player, @Nullable Element element, @Nullable MasteryBonusType type) {
        if (player == null || element == null || type == null) {
            return 0.0f;
        }
        float sum = 0.0f;
        for (String nodeId : getUnlockedNodes(player, element)) {
            ElementMasteryNode node = ElementMasteryTreeRegistry.getNode(element, nodeId);
            if (node != null && node.bonusType() == type) {
                sum += node.value();
            }
        }
        return sum;
    }

    public static float getReactionDamageMultiplier(@Nullable Player player,
                                                    @Nullable Element aura,
                                                    @Nullable Element trigger) {
        return (1.0f + getBonus(player, aura, MasteryBonusType.REACTION_DAMAGE))
                * (1.0f + getBonus(player, trigger, MasteryBonusType.REACTION_DAMAGE));
    }

    public static float getStatusDurationMultiplier(@Nullable Player player, @Nullable Element element) {
        return 1.0f + getBonus(player, element, MasteryBonusType.STATUS_DURATION);
    }

    public static float getEnergyGainMultiplier(@Nullable Player player, @Nullable Element element) {
        return 1.0f + getBonus(player, element, MasteryBonusType.ENERGY_GAIN);
    }

    public static float getChainContributionMultiplier(@Nullable Player player, @Nullable Element element) {
        return 1.0f + getBonus(player, element, MasteryBonusType.CHAIN_CONTRIBUTION);
    }

    public static float getShieldEfficiencyMultiplier(@Nullable Player player, @Nullable Element shieldElement) {
        return 1.0f + getBonus(player, shieldElement, MasteryBonusType.SHIELD_EFFICIENCY);
    }

    public static float getBurstDurationMultiplier(@Nullable Player player, @Nullable Element element) {
        return 1.0f + getBonus(player, element, MasteryBonusType.BURST_DURATION);
    }
}
