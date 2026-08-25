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

    public static void addXp(Player player, @javax.annotation.Nullable Element element, float amount) {
        if (player == null || element == null || amount <= 0 || Float.isNaN(amount)) {
            return;
        }
        setXp(player, element, getXp(player, element) + amount);
    }

    /** 精通节点解锁进度：已解锁数量 / 树内节点总数（0~1；空树返回 0） */
    public static float getTreeProgress(Player player, Element element) {
        List<ElementMasteryNode> tree = ElementMasteryTreeRegistry.getTree(element);
        if (tree.isEmpty()) {
            return 0.0f;
        }
        return Math.min(1.0f, getUnlocked(player, element).size() / (float) tree.size());
    }

    // ===== 解锁 =====

    public static boolean isUnlocked(Player player, Element element, String nodeId) {
        return getUnlocked(player, element).contains(nodeId);
    }

    public static List<String> getUnlocked(Player player, Element element) {
        if (player == null || element == null) {
            return List.of();
        }
        String raw = player.getPersistentData().getString(UNLOCKED_PREFIX + element.getId());
        if (raw == null || raw.isEmpty()) {
            return List.of();
        }
        // 去重：并发/重复写入曾可能在字符串里留下重复 id，进而让同一节点的加成被重复累加
        List<String> result = new ArrayList<>();
        for (String id : raw.split(",")) {
            String trimmed = id.trim();
            if (!trimmed.isEmpty() && !result.contains(trimmed)) {
                result.add(trimmed);
            }
        }
        return result;
    }

    /**
     * 解锁一个精通节点：校验未解锁、节点存在、经验足够，然后<b>扣除</b>经验并记录。
     *
     * <p>旧实现只做经验门槛判定却从不扣除——一旦经验越过某节点的门槛，
     * 该门槛下的所有节点都变成免费，精通树失去了「取舍」这一核心成长维度。</p>
     *
     * @return 是否解锁成功
     */
    public static boolean unlockNode(Player player, Element element, String nodeId) {
        if (player == null || element == null || nodeId == null || nodeId.isBlank()) {
            return false;
        }
        if (isUnlocked(player, element, nodeId)) {
            return false;
        }
        ElementMasteryNode node = ElementMasteryTreeRegistry.getNode(element, nodeId);
        if (node == null) {
            return false;
        }
        float xp = getXp(player, element);
        if (xp < node.xpCost()) {
            return false;
        }
        setXp(player, element, xp - node.xpCost());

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

    /**
     * 汇总某元素精通树中指定类型的加成总量。
     *
     * <p>只遍历一次已解锁列表，并按节点类型累加；节点不存在的陈旧 id 自动忽略
     * （元素/节点可能来自已卸载的附属 mod）。</p>
     */
    public static float getBonus(Player player, @javax.annotation.Nullable Element element, MasteryBonusType type) {
        if (player == null || element == null || type == null) {
            return 0.0f;
        }
        float sum = 0.0f;
        for (String nodeId : getUnlocked(player, element)) {
            ElementMasteryNode node = ElementMasteryTreeRegistry.getNode(element, nodeId);
            if (node != null && node.bonusType() == type) {
                sum += node.value();
            }
        }
        return sum;
    }

    /** 反应伤害倍率：参与反应的两个元素各自的加成相乘 */
    public static float getReactionDamageMultiplier(Player player, @javax.annotation.Nullable Element a,
                                                    @javax.annotation.Nullable Element b) {
        return (1.0f + getBonus(player, a, MasteryBonusType.REACTION_DAMAGE))
                * (1.0f + getBonus(player, b, MasteryBonusType.REACTION_DAMAGE));
    }

    public static float getStatusDurationMultiplier(Player player, @javax.annotation.Nullable Element element) {
        return 1.0f + getBonus(player, element, MasteryBonusType.STATUS_DURATION);
    }

    public static float getEnergyGainMultiplier(Player player, @javax.annotation.Nullable Element element) {
        return 1.0f + getBonus(player, element, MasteryBonusType.ENERGY_GAIN);
    }

    public static float getChainContributionMultiplier(Player player, @javax.annotation.Nullable Element element) {
        return 1.0f + getBonus(player, element, MasteryBonusType.CHAIN_CONTRIBUTION);
    }

    public static float getShieldEfficiencyMultiplier(Player player, @javax.annotation.Nullable Element shieldElement) {
        return 1.0f + getBonus(player, shieldElement, MasteryBonusType.SHIELD_EFFICIENCY);
    }

    public static float getBurstDurationMultiplier(Player player, @javax.annotation.Nullable Element element) {
        return 1.0f + getBonus(player, element, MasteryBonusType.BURST_DURATION);
    }
}
