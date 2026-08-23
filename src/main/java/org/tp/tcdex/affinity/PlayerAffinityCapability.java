package org.tp.tcdex.affinity;

import net.minecraft.core.Direction;
import net.minecraft.nbt.CompoundTag;
import net.minecraft.nbt.ListTag;
import net.minecraft.nbt.StringTag;
import net.minecraft.nbt.Tag;
import net.minecraft.resources.ResourceLocation;
import net.minecraft.world.entity.Entity;
import net.minecraft.world.entity.player.Player;
import net.minecraftforge.common.capabilities.Capability;
import net.minecraftforge.common.capabilities.CapabilityManager;
import net.minecraftforge.common.capabilities.CapabilityToken;
import net.minecraftforge.common.capabilities.ICapabilityProvider;
import net.minecraftforge.common.capabilities.ICapabilitySerializable;
import net.minecraftforge.common.util.LazyOptional;
import net.minecraftforge.event.AttachCapabilitiesEvent;
import net.minecraftforge.eventbus.api.SubscribeEvent;
import net.minecraftforge.fml.common.Mod;
import org.tp.tcdex.Tcdex;
import org.tp.tcdex.element.ElementManager;

import javax.annotation.Nullable;
import java.util.ArrayList;
import java.util.List;
import org.tp.tcdex.element.Element;

/**
 * 玩家元素亲和 Capability。
 */
@Mod.EventBusSubscriber(modid = Tcdex.MODID, bus = Mod.EventBusSubscriber.Bus.FORGE)
public final class PlayerAffinityCapability {

    public static final ResourceLocation ID = ResourceLocation.fromNamespaceAndPath(Tcdex.MODID, "element_affinity");

    public static final Capability<IElementAffinity> ELEMENT_AFFINITY =
            CapabilityManager.get(new CapabilityToken<>() {
            });

    private PlayerAffinityCapability() {
    }

    public static LazyOptional<IElementAffinity> get(Player player) {
        return player.getCapability(ELEMENT_AFFINITY);
    }

    @SubscribeEvent
    public static void onAttachCapabilities(AttachCapabilitiesEvent<Entity> event) {
        if (event.getObject() instanceof Player) {
            event.addCapability(ID, new Provider());
        }
    }

    private static class Provider implements ICapabilitySerializable<CompoundTag> {

        private final PlayerElementAffinity instance = new PlayerElementAffinity();
        private final LazyOptional<IElementAffinity> optional = LazyOptional.of(() -> instance);

        @Override
        public <T> LazyOptional<T> getCapability(Capability<T> cap, @Nullable Direction side) {
            return cap == ELEMENT_AFFINITY ? optional.cast() : LazyOptional.empty();
        }

        @Override
        public CompoundTag serializeNBT() {
            CompoundTag tag = new CompoundTag();
            if (instance.getPrimary() != null) {
                tag.putString("primary", instance.getPrimary().getId());
            }
            ListTag list = new ListTag();
            for (org.tp.tcdex.element.Element element : instance.getSecondary()) {
                list.add(StringTag.valueOf(element.getId()));
            }
            tag.put("secondary", list);
            return tag;
        }

        @Override
        public void deserializeNBT(CompoundTag nbt) {
            instance.setPrimary(nbt.contains("primary") ? ElementManager.parseElement(nbt.getString("primary")) : null);
            List<org.tp.tcdex.element.Element> secondary = new ArrayList<>();
            ListTag list = nbt.getList("secondary", Tag.TAG_STRING);
            for (int i = 0; i < list.size(); i++) {
                org.tp.tcdex.element.Element element = ElementManager.parseElement(list.getString(i));
                if (element != null) {
                    secondary.add(element);
                }
            }
            instance.setSecondary(secondary);
        }
    }
}
