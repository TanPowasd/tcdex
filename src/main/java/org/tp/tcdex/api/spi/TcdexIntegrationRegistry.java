package org.tp.tcdex.api.spi;

import net.minecraftforge.event.server.ServerStartingEvent;
import net.minecraftforge.event.server.ServerStoppingEvent;
import net.minecraftforge.eventbus.api.IEventBus;
import net.minecraftforge.fml.ModList;
import net.minecraftforge.fml.event.lifecycle.FMLCommonSetupEvent;

import java.util.Collections;
import java.util.List;
import java.util.Objects;
import java.util.concurrent.CopyOnWriteArrayList;
import java.util.function.BooleanSupplier;
import java.util.function.Consumer;

/**
 * 外部联动 Add 包注册表与流式构建器。
 */
public final class TcdexIntegrationRegistry {

    private static final List<TcdexIntegration> REGISTERED = new CopyOnWriteArrayList<>();
    private static final List<TcdexIntegration> ACTIVE = new CopyOnWriteArrayList<>();
    private static volatile Consumer<TcdexIntegration> lateHandler;

    private TcdexIntegrationRegistry() {
    }

    public static void register(TcdexIntegration integration) {
        if (integration == null) {
            return;
        }
        REGISTERED.add(integration);
        Consumer<TcdexIntegration> handler = lateHandler;
        if (handler != null) {
            handler.accept(integration);
        }
    }

    public static void markActive(TcdexIntegration integration) {
        if (integration != null && !ACTIVE.contains(integration)) {
            ACTIVE.add(integration);
        }
    }

    public static void setLateInitHandler(Consumer<TcdexIntegration> handler) {
        lateHandler = handler;
    }

    public static List<TcdexIntegration> registered() {
        return Collections.unmodifiableList(REGISTERED);
    }

    public static List<TcdexIntegration> active() {
        return Collections.unmodifiableList(ACTIVE);
    }

    public static boolean isModIntegrated(String modId) {
        return ACTIVE.stream().anyMatch(i -> i.modId().equals(modId));
    }

    public static Builder builder(String modId) {
        return new Builder(modId);
    }

    public static final class Builder {
        private final String modId;
        private String displayName;
        private BooleanSupplier shouldLoad;
        private Consumer<IEventBus> onInit = bus -> {};
        private Consumer<FMLCommonSetupEvent> onCommonSetup = e -> {};
        private Consumer<ServerStartingEvent> onServerStarting = e -> {};
        private Consumer<ServerStoppingEvent> onServerStopping = e -> {};

        private Builder(String modId) {
            this.modId = Objects.requireNonNull(modId);
            this.displayName = modId;
            this.shouldLoad = () -> ModList.get().isLoaded(modId);
        }

        public Builder displayName(String val) { this.displayName = val; return this; }
        public Builder shouldLoad(BooleanSupplier fn) { this.shouldLoad = Objects.requireNonNull(fn); return this; }
        public Builder onInit(Consumer<IEventBus> fn) { this.onInit = Objects.requireNonNull(fn); return this; }
        public Builder onCommonSetup(Consumer<FMLCommonSetupEvent> fn) { this.onCommonSetup = Objects.requireNonNull(fn); return this; }
        public Builder onServerStarting(Consumer<ServerStartingEvent> fn) { this.onServerStarting = Objects.requireNonNull(fn); return this; }
        public Builder onServerStopping(Consumer<ServerStoppingEvent> fn) { this.onServerStopping = Objects.requireNonNull(fn); return this; }

        public TcdexIntegration register() {
            TcdexIntegration instance = new TcdexIntegration() {
                @Override public String modId() { return modId; }
                @Override public String displayName() { return displayName; }
                @Override public boolean shouldLoad() { return shouldLoad.getAsBoolean(); }
                @Override public void init(IEventBus bus) { onInit.accept(bus); }
                @Override public void onCommonSetup(FMLCommonSetupEvent e) { onCommonSetup.accept(e); }
                @Override public void onServerStarting(ServerStartingEvent e) { onServerStarting.accept(e); }
                @Override public void onServerStopping(ServerStoppingEvent e) { onServerStopping.accept(e); }
            };
            TcdexIntegrationRegistry.register(instance);
            return instance;
        }
    }
}
