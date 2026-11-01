package org.tp.tcdex.api.spi;

import net.minecraftforge.event.server.ServerStartingEvent;
import net.minecraftforge.event.server.ServerStoppingEvent;
import net.minecraftforge.eventbus.api.IEventBus;
import net.minecraftforge.fml.ModList;
import net.minecraftforge.fml.event.lifecycle.FMLCommonSetupEvent;

/**
 * 外部联动 Add 包统一生命周期接口。
 */
public interface TcdexIntegration {

    String modId();

    default String displayName() {
        return modId();
    }

    default boolean shouldLoad() {
        return ModList.get().isLoaded(modId());
    }

    default void init(IEventBus modEventBus) {}

    default void onCommonSetup(FMLCommonSetupEvent event) {}

    default void onServerStarting(ServerStartingEvent event) {}

    default void onServerStopping(ServerStoppingEvent event) {}
}
