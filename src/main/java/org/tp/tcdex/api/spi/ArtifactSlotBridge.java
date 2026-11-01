package org.tp.tcdex.api.spi;

import net.minecraft.world.entity.player.Player;
import net.minecraft.world.item.ItemStack;

import java.util.List;
import java.util.Objects;

/**
 * 圣遗物装备槽位桥接 SPI（Curios 未安装时默认返回空列表，实现核心零 Curios 硬依赖）。
 */
public interface ArtifactSlotBridge {

    ArtifactSlotBridge NOOP = player -> List.of();

    final class Holder {
        private static volatile ArtifactSlotBridge current = NOOP;
    }

    static ArtifactSlotBridge get() {
        return Holder.current;
    }

    static boolean isActive() {
        return Holder.current != NOOP;
    }

    static void install(ArtifactSlotBridge bridge) {
        Holder.current = Objects.requireNonNull(bridge, "bridge");
    }

    /** 返回玩家当前已穿戴的全部圣遗物物品栈（只读） */
    List<ItemStack> getEquippedArtifacts(Player player);
}
