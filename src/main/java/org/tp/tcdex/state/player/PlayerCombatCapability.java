package org.tp.tcdex.state.player;

import net.minecraft.core.Direction;
import net.minecraft.nbt.CompoundTag;
import net.minecraft.resources.ResourceLocation;
import net.minecraft.world.entity.Entity;
import net.minecraft.world.entity.player.Player;
import net.minecraftforge.common.capabilities.Capability;
import net.minecraftforge.common.capabilities.CapabilityManager;
import net.minecraftforge.common.capabilities.CapabilityToken;
import net.minecraftforge.common.capabilities.ICapabilitySerializable;
import net.minecraftforge.common.capabilities.RegisterCapabilitiesEvent;
import net.minecraftforge.common.util.LazyOptional;
import net.minecraftforge.event.AttachCapabilitiesEvent;
import net.minecraftforge.event.entity.player.PlayerEvent;
import org.tp.tcdex.core.TcdexConstants;

import javax.annotation.Nullable;
import java.util.Optional;

/**
 * 玩家统一战斗档案 Forge Capability 注册、挂载与克隆管理。
 */
public final class PlayerCombatCapability {

    public static final ResourceLocation ID = TcdexConstants.id("combat_profile");

    public static final Capability<PlayerCombatProfile> CAPABILITY =
            CapabilityManager.get(new CapabilityToken<>() {});

    private PlayerCombatCapability() {
    }

    public static LazyOptional<PlayerCombatProfile> getLazy(Player player) {
        return player.getCapability(CAPABILITY);
    }

    public static Optional<PlayerCombatProfile> get(@Nullable Player player) {
        if (player == null) {
            return Optional.empty();
        }
        return player.getCapability(CAPABILITY).resolve();
    }

    @Nullable
    public static PlayerCombatProfile getOrNull(@Nullable Player player) {
        return get(player).orElse(null);
    }

    public static void onRegisterCapabilities(RegisterCapabilitiesEvent event) {
        event.register(PlayerCombatProfile.class);
    }

    public static void onAttachEntityCapabilities(AttachCapabilitiesEvent<Entity> event) {
        if (event.getObject() instanceof Player) {
            Provider provider = new Provider();
            event.addCapability(ID, provider);
            event.addListener(provider::invalidate);
        }
    }

    public static void onPlayerClone(PlayerEvent.Clone event) {
        Player original = event.getOriginal();
        Player clone = event.getEntity();
        original.reviveCaps();
        try {
            get(original).ifPresent(from ->
                    get(clone).ifPresent(to -> to.copyFrom(from, event.isWasDeath())));
        } finally {
            original.invalidateCaps();
        }
    }

    public static void onPlayerChangedDimension(PlayerEvent.PlayerChangedDimensionEvent event) {
        get(event.getEntity()).ifPresent(profile -> {
            profile.clearFocusTarget();
            profile.setActiveCoopSessionId(null);
        });
    }

    private static final class Provider implements ICapabilitySerializable<CompoundTag> {

        private final PlayerCombatProfile instance = new PlayerCombatProfile();
        private final LazyOptional<PlayerCombatProfile> optional = LazyOptional.of(() -> instance);

        @Override
        public <T> LazyOptional<T> getCapability(Capability<T> cap, @Nullable Direction side) {
            return cap == CAPABILITY ? optional.cast() : LazyOptional.empty();
        }

        @Override
        public CompoundTag serializeNBT() {
            return instance.serializeNBT();
        }

        @Override
        public void deserializeNBT(CompoundTag nbt) {
            instance.deserializeNBT(nbt);
        }

        void invalidate() {
            optional.invalidate();
        }
    }
}
