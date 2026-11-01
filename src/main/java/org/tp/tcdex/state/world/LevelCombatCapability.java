package org.tp.tcdex.state.world;

import net.minecraft.core.Direction;
import net.minecraft.resources.ResourceLocation;
import net.minecraft.server.level.ServerLevel;
import net.minecraft.world.level.Level;
import net.minecraftforge.common.capabilities.Capability;
import net.minecraftforge.common.capabilities.CapabilityManager;
import net.minecraftforge.common.capabilities.CapabilityToken;
import net.minecraftforge.common.capabilities.ICapabilityProvider;
import net.minecraftforge.common.capabilities.RegisterCapabilitiesEvent;
import net.minecraftforge.common.util.LazyOptional;
import net.minecraftforge.event.AttachCapabilitiesEvent;
import org.tp.tcdex.core.TcdexConstants;

import javax.annotation.Nullable;
import java.util.Optional;

/**
 * {@link ServerLevel} 维度的战斗临时状态 Capability。
 */
public final class LevelCombatCapability {

    public static final ResourceLocation ID = TcdexConstants.id("level_combat_world");

    public static final Capability<LevelCombatWorld> CAPABILITY =
            CapabilityManager.get(new CapabilityToken<>() {});

    private LevelCombatCapability() {
    }

    public static Optional<LevelCombatWorld> get(@Nullable Level level) {
        if (!(level instanceof ServerLevel serverLevel)) {
            return Optional.empty();
        }
        return serverLevel.getCapability(CAPABILITY).resolve();
    }

    public static void onRegisterCapabilities(RegisterCapabilitiesEvent event) {
        event.register(LevelCombatWorld.class);
    }

    public static void onAttachLevelCapabilities(AttachCapabilitiesEvent<Level> event) {
        if (event.getObject() instanceof ServerLevel) {
            Provider provider = new Provider();
            event.addCapability(ID, provider);
            event.addListener(provider::invalidate);
        }
    }

    private static final class Provider implements ICapabilityProvider {
        private final LevelCombatWorld instance = new LevelCombatWorld();
        private final LazyOptional<LevelCombatWorld> optional = LazyOptional.of(() -> instance);

        @Override
        public <T> LazyOptional<T> getCapability(Capability<T> cap, @Nullable Direction side) {
            return cap == CAPABILITY ? optional.cast() : LazyOptional.empty();
        }

        void invalidate() {
            instance.clearAll();
            optional.invalidate();
        }
    }
}
