package org.tp.tcdex.domain.artifact;

import net.minecraft.nbt.CompoundTag;
import net.minecraft.network.chat.Component;
import net.minecraft.world.item.Item;
import net.minecraft.world.item.ItemStack;
import net.minecraft.world.item.TooltipFlag;
import net.minecraft.world.level.Level;
import org.jetbrains.annotations.Nullable;
import org.tp.tcdex.api.artifact.ArtifactSlot;
import org.tp.tcdex.api.artifact.ArtifactStat;

import java.util.List;

/**
 * 圣遗物物品（纯原版实现，零外部 Mod 依赖）。
 *
 * <p>当安装 Curios 时，由 {@code integration.curios} 动态挂载槽位装备与原版属性修饰符能力。</p>
 */
public class ArtifactItem extends Item {

    private final ArtifactSlot slot;

    public ArtifactItem(ArtifactSlot slot) {
        super(new Item.Properties().stacksTo(1));
        this.slot = slot;
    }

    public ArtifactSlot slot() {
        return slot;
    }

    public static void setStat(ItemStack stack, ArtifactStat stat, float value) {
        stack.getOrCreateTag().putFloat(stat.id(), value);
    }

    /** 只读获取属性值，绝不给无 NBT 堆栈附带空 Tag */
    public static float getStat(ItemStack stack, ArtifactStat stat) {
        CompoundTag tag = stack.getTag();
        return tag == null ? 0.0f : tag.getFloat(stat.id());
    }

    public static float getStat(CompoundTag tag, ArtifactStat stat) {
        return tag.getFloat(stat.id());
    }

    @Override
    public void appendHoverText(ItemStack stack, @Nullable Level level, List<Component> tooltip, TooltipFlag flag) {
        tooltip.add(Component.translatable("item.tcdex.artifact.slot",
                Component.translatable("item.tcdex.artifact.slot." + slot.id())));
        for (ArtifactStat stat : ArtifactStat.values()) {
            float value = getStat(stack, stat);
            if (value != 0.0f) {
                tooltip.add(Component.literal("  " + stat.id() + ": " + value));
            }
        }
        super.appendHoverText(stack, level, tooltip, flag);
    }
}
