package org.tp.tcdex.core.registry;

import net.minecraft.world.item.Item;
import net.minecraftforge.eventbus.api.IEventBus;
import net.minecraftforge.registries.DeferredRegister;
import net.minecraftforge.registries.ForgeRegistries;
import net.minecraftforge.registries.RegistryObject;
import org.tp.tcdex.api.artifact.ArtifactSlot;
import org.tp.tcdex.core.TcdexConstants;
import org.tp.tcdex.domain.artifact.ArtifactItem;

/**
 * TCDEX 物品注册表（保留全部 10 个原版物品注册名）。
 */
public final class TcdexItems {

    public static final DeferredRegister<Item> ITEMS =
            DeferredRegister.create(ForgeRegistries.ITEMS, TcdexConstants.MODID);

    public static final RegistryObject<Item> MY_LOVE =
            ITEMS.register("my_love", () -> new Item(new Item.Properties()));

    public static final RegistryObject<Item> LIGHT_ESSENCE =
            ITEMS.register("light_essence", () -> new Item(new Item.Properties()));

    public static final RegistryObject<Item> GUARDIAN_EMBLEM =
            ITEMS.register("guardian_emblem", () -> new Item(new Item.Properties()));

    public static final RegistryObject<Item> LIGHT_ORB =
            ITEMS.register("light_orb", () -> new Item(new Item.Properties()));

    public static final RegistryObject<Item> ELEMENT_ENERGY_ORB =
            ITEMS.register("element_energy_orb", () -> new Item(new Item.Properties()));

    public static final RegistryObject<ArtifactItem> ARTIFACT_FLOWER =
            ITEMS.register("artifact_flower", () -> new ArtifactItem(ArtifactSlot.FLOWER));
    public static final RegistryObject<ArtifactItem> ARTIFACT_PLUME =
            ITEMS.register("artifact_plume", () -> new ArtifactItem(ArtifactSlot.PLUME));
    public static final RegistryObject<ArtifactItem> ARTIFACT_SANDS =
            ITEMS.register("artifact_sands", () -> new ArtifactItem(ArtifactSlot.SANDS));
    public static final RegistryObject<ArtifactItem> ARTIFACT_GOBLET =
            ITEMS.register("artifact_goblet", () -> new ArtifactItem(ArtifactSlot.GOBLET));
    public static final RegistryObject<ArtifactItem> ARTIFACT_CIRCLET =
            ITEMS.register("artifact_circlet", () -> new ArtifactItem(ArtifactSlot.CIRCLET));

    private TcdexItems() {
    }

    public static void register(IEventBus bus) {
        ITEMS.register(bus);
    }
}
