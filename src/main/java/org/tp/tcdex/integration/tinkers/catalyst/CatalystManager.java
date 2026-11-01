package org.tp.tcdex.integration.tinkers.catalyst;

import net.minecraft.resources.ResourceLocation;
import net.minecraft.world.item.ItemStack;
import org.tp.tcdex.core.TcdexConstants;
import slimeknights.tconstruct.library.tools.nbt.ToolStack;

/**
 * 匠魂武器元素催化服务（通过元素攻击累积催化等级，放大元素反应伤害/持续/范围并缩短冷却）。
 */
public final class CatalystManager {

    public static final ResourceLocation PROGRESS_KEY = TcdexConstants.id("catalyst_progress");
    public static final ResourceLocation LEVEL_KEY = TcdexConstants.id("catalyst_level");

    public static final int MAX_LEVEL = 5;
    public static final int PROGRESS_PER_LEVEL = 100;

    private CatalystManager() {
    }

    public static int getLevel(ToolStack tool) {
        return tool.getPersistentData().getInt(LEVEL_KEY);
    }

    public static int getProgress(ToolStack tool) {
        return tool.getPersistentData().getInt(PROGRESS_KEY);
    }

    public static boolean addProgress(ToolStack tool, ItemStack stack, int amount) {
        int level = getLevel(tool);
        if (level >= MAX_LEVEL || amount <= 0) {
            return false;
        }
        int progress = getProgress(tool) + amount;
        boolean leveled = false;
        while (progress >= PROGRESS_PER_LEVEL && level < MAX_LEVEL) {
            progress -= PROGRESS_PER_LEVEL;
            level++;
            leveled = true;
        }
        tool.getPersistentData().putInt(PROGRESS_KEY, progress);
        tool.getPersistentData().putInt(LEVEL_KEY, level);
        if (leveled) {
            tool.updateStack(stack);
        }
        return leveled;
    }

    public static float getDamageMultiplier(ToolStack tool) {
        return 1.0f + getLevel(tool) * 0.10f;
    }

    public static float getDurationMultiplier(ToolStack tool) {
        return 1.0f + getLevel(tool) * 0.05f;
    }

    public static float getRadiusBonus(ToolStack tool) {
        return getLevel(tool) * 0.5f;
    }

    public static int getCooldownReduction(ToolStack tool) {
        return getLevel(tool) * 2;
    }
}
