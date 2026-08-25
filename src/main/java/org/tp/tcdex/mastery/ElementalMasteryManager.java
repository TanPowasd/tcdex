package org.tp.tcdex.mastery;

import net.minecraft.world.entity.player.Player;
import net.minecraft.world.item.ItemStack;
import org.tp.tcdex.api.TcdexTools;
import org.tp.tcdex.artifact.ArtifactManager;

import java.util.List;

/**
 * 元素精通（Elemental Mastery）<b>全局属性</b>管理器。
 *
 * <p>与按元素分支成长的 {@link ElementMasteryManager}（精通<b>树</b>）分工：
 * <ul>
 *   <li>本类 = 单一标量「元素精通值」，来源为玩家持久数据 + 匠魂词条 + 圣遗物，
 *       作用于<b>全部</b>元素反应的伤害/持续/范围/冷却/附着消耗；</li>
 *   <li>{@link ElementMasteryManager} = 每元素独立的经验与节点解锁，
 *       作用于<b>该元素</b>相关的反应伤害、状态时长、能量获取、连携贡献等。</li>
 * </ul>
 * 两者在 {@code ElementReactionEngine} 中<b>依次</b>乘算：标量提供普适基线，
 * 精通树提供专精倾向。命名相近但语义不同，改动任一方前请先确认这一分工。</p>
 */
public final class ElementalMasteryManager {

    /** 玩家持久数据中的基础元素精通 tag */
    public static final String MASTERY_TAG = "tcdex_elemental_mastery";

    /** 每个元素精通词条等级提供的精通值 */
    public static final int MASTERY_PER_LEVEL = 20;

    /** 每点精通提升的反应伤害比例（0.5%） */
    private static final float DAMAGE_PER_MASTERY = 0.005f;
    /** 每点精通提升的反应持续时间比例（0.2%） */
    private static final float DURATION_PER_MASTERY = 0.002f;
    /** 每点精通增加的反应范围（格） */
    private static final float RADIUS_PER_MASTERY = 0.01f;
    /** 每点精通降低的反应冷却比例（0.1%） */
    private static final float COOLDOWN_REDUCTION_PER_MASTERY = 0.001f;
    /** 每点精通降低的附着消耗比例（0.1%） */
    private static final float AURA_COST_REDUCTION_PER_MASTERY = 0.001f;
    /** 冷却缩减下限（不低于原冷却的 20%） */
    private static final float MIN_COOLDOWN_MULTIPLIER = 0.2f;
    /** 附着消耗缩减下限（不低于原消耗的 10%） */
    private static final float MIN_AURA_COST_MULTIPLIER = 0.1f;

    private ElementalMasteryManager() {
    }

    /** 获取玩家当前总元素精通 = 基础值 + 匠魂词条 + 圣遗物 */
    public static int getMastery(Player player) {
        if (player == null) {
            return 0;
        }
        int mastery = getBaseMastery(player);
        if (TcdexTools.isAvailable()) {
            var bridge = TcdexTools.bridge();
            for (ItemStack stack : TcdexTools.allEquipped(player)) {
                mastery += bridge.getToolElementalMastery(stack);
            }
        }
        mastery += ArtifactManager.getTotalMastery(player);
        return Math.max(0, mastery);
    }

    /** 设置玩家基础元素精通（不影响词条/圣遗物提供的部分） */
    public static void setMastery(Player player, int value) {
        player.getPersistentData().putInt(MASTERY_TAG, Math.max(0, value));
    }

    /** 增加玩家基础元素精通（基于基础值累加，不会把装备加成烙进基础值） */
    public static void addMastery(Player player, int amount) {
        setMastery(player, getBaseMastery(player) + amount);
    }

    /** 获取玩家基础元素精通（持久数据部分） */
    public static int getBaseMastery(Player player) {
        return player == null ? 0 : player.getPersistentData().getInt(MASTERY_TAG);
    }

    /** 反应伤害倍率：1 + 精通 × 0.5% */
    public static float getDamageMultiplier(Player player) {
        return 1.0f + getMastery(player) * DAMAGE_PER_MASTERY;
    }

    /** 反应持续时间倍率：1 + 精通 × 0.2% */
    public static float getDurationMultiplier(Player player) {
        return 1.0f + getMastery(player) * DURATION_PER_MASTERY;
    }

    /** 反应范围加成（格）：精通 × 0.01 */
    public static float getRadiusBonus(Player player) {
        return getMastery(player) * RADIUS_PER_MASTERY;
    }

    /** 反应冷却倍率：1 - 精通 × 0.1%，下限 20% */
    public static float getCooldownMultiplier(Player player) {
        return Math.max(MIN_COOLDOWN_MULTIPLIER, 1.0f - getMastery(player) * COOLDOWN_REDUCTION_PER_MASTERY);
    }

    /** 附着消耗倍率：1 - 精通 × 0.1%，下限 10% */
    public static float getAuraCostMultiplier(Player player) {
        return Math.max(MIN_AURA_COST_MULTIPLIER, 1.0f - getMastery(player) * AURA_COST_REDUCTION_PER_MASTERY);
    }

    /** 玩家所有已装备/手持的匠魂装备（供调试/附属查询） */
    public static List<ItemStack> getEquippedTools(Player player) {
        return TcdexTools.allEquipped(player);
    }
}
