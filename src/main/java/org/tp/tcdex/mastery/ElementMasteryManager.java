package org.tp.tcdex.mastery;

import net.minecraft.core.particles.ParticleTypes;
import net.minecraft.nbt.CompoundTag;
import net.minecraft.server.level.ServerLevel;
import net.minecraft.sounds.SoundEvents;
import net.minecraft.sounds.SoundSource;
import net.minecraft.world.entity.player.Player;
import org.tp.tcdex.element.Element;

import java.util.ArrayList;
import java.util.List;

/**
 * 玩家元素精通树管理器（命令/API 第一版）。
 *
 * <p>经验与已解锁节点保存在玩家 PersistentData 中，按元素 id 分 tag：
 * {@code tcdex_mastery_xp_<id>} 与 {@code tcdex_mastery_unlocked_<id>}。</p>
 */
public final class ElementMasteryManager {

    private static final String XP_PREFIX = "tcdex_mastery_xp_";
    private static final String UNLOCKED_PREFIX = "tcdex_mastery_unlocked_";

    private ElementMasteryManager() {
    }

    // ===== 经验 =====

    public static float getXp(Player player, Element element) {
        if (player == null || element == null) {
            return 0;
        }
        return player.getPersistentData().getFloat(XP_PREFIX + element.getId());
    }

    public static void setXp(Player player, Element element, float xp) {
        if (player == null || element == null) {
            return;
        }
        player.getPersistentData().putFloat(XP_PREFIX + element.getId(), Math.max(0, xp));
    }

    public static void addXp(Player player, Element element, float amount) {
        if (player == null || element == null || amount <= 0) {
            return;
        }
        setXp(player, element, getXp(player, element) + amount);
    }

    // ===== 解锁 =====

    public static boolean isUnlocked(Player player, Element element, String nodeId) {
        return getUnlocked(player, element).contains(nodeId);
    }

    public static List<String> getUnlocked(Player player, Element element) {
        List<String> result = new ArrayList<>();
        if (player == null || element == null) {
            return result;
        }
        String raw = player.getPersistentData().getString(UNLOCKED_PREFIX + element.getId());
        if (raw == null || raw.isEmpty()) {
            return result;
        }
        for (String id : raw.split(",")) {
            if (!id.isBlank()) {
                result.add(id);
            }
        }
        return result;
    }

    public static boolean unlockNode(Player player, Element element, String nodeId) {
        if (player == null || element == null || nodeId == null) {
            return false;
        }
        if (isUnlocked(player, element, nodeId)) {
            return false;
        }
        ElementMasteryNode node = ElementMasteryTreeRegistry.getNode(element, nodeId);
        if (node == null || getXp(player, element) < node.xpCost()) {
            return false;
        }
        List<String> unlocked = new ArrayList<>(getUnlocked(player, element));
        unlocked.add(nodeId);
        player.getPersistentData().putString(UNLOCKED_PREFIX + element.getId(), String.join(",", unlocked));
        return true;
    }

    public static void resetTree(Player player, Element element) {
        if (player == null || element == null) {
            return;
        }
        player.getPersistentData().remove(XP_PREFIX + element.getId());
        player.getPersistentData().remove(UNLOCKED_PREFIX + element.getId());
    }

    /** 解锁精通节点后的表现反馈（服务端） */
    public static void playUnlockEffect(Player player, Element element) {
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

    // ===== 加成汇总 =====

    public static float getBonus(Player player, Element element, MasteryBonusType type) {
        float sum = 0.0f;
        if (player == null || element == null) {
            return 0;
        }
        for (String nodeId : getUnlocked(player, element)) {
            ElementMasteryNode node = ElementMasteryTreeRegistry.getNode(element, nodeId);
            if (node != null && node.bonusType() == type) {
                sum += node.value();
            }
        }
        return sum;
    }

    public static float getReactionDamageMultiplier(Player player, Element a, Element b) {
        return (1.0f + getBonus(player, a, MasteryBonusType.REACTION_DAMAGE))
                * (1.0f + getBonus(player, b, MasteryBonusType.REACTION_DAMAGE));
    }

    public static float getStatusDurationMultiplier(Player player, Element element) {
        return 1.0f + getBonus(player, element, MasteryBonusType.STATUS_DURATION);
    }

    public static float getEnergyGainMultiplier(Player player, Element element) {
        return 1.0f + getBonus(player, element, MasteryBonusType.ENERGY_GAIN);
    }

    public static float getChainContributionMultiplier(Player player, Element element) {
        return 1.0f + getBonus(player, element, MasteryBonusType.CHAIN_CONTRIBUTION);
    }

    public static float getShieldEfficiencyMultiplier(Player player, Element shieldElement) {
        return 1.0f + getBonus(player, shieldElement, MasteryBonusType.SHIELD_EFFICIENCY);
    }

    public static float getBurstDurationMultiplier(Player player, Element element) {
        return 1.0f + getBonus(player, element, MasteryBonusType.BURST_DURATION);
    }
}
