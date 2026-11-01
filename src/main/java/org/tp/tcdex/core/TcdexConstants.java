package org.tp.tcdex.core;

import net.minecraft.resources.ResourceLocation;

/**
 * TCDEX 全局常量与命名空间辅助方法。
 */
public final class TcdexConstants {

    public static final String MODID = "tcdex";

    private TcdexConstants() {
    }

    public static ResourceLocation id(String path) {
        return ResourceLocation.fromNamespaceAndPath(MODID, path);
    }
}
