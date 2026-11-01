package org.tp.tcdex.core.registry;

import net.minecraft.core.registries.Registries;
import net.minecraft.network.chat.Component;
import net.minecraft.world.item.CreativeModeTab;
import net.minecraft.world.item.ItemStack;
import net.minecraftforge.eventbus.api.IEventBus;
import net.minecraftforge.registries.DeferredRegister;
import net.minecraftforge.registries.RegistryObject;
import org.tp.tcdex.core.TcdexConstants;

/**
 * TCDEX 创造模式物品栏注册表。
 */
public final class TcdexCreativeTabs {

    public static final DeferredRegister<CreativeModeTab> TABS =
            DeferredRegister.create(Registries.CREATIVE_MODE_TAB, TcdexConstants.MODID);

    public static final RegistryObject<CreativeModeTab> TCDEX_TAB =
            TABS.register("tcdex_tab", () -> CreativeModeTab.builder()
                    .icon(() -> new ItemStack(TcdexItems.MY_LOVE.get()))
                    .title(Component.translatable("itemGroup.tcdex_tab"))
                    .displayItems((params, out) -> {
                        out.accept(TcdexItems.LIGHT_ESSENCE.get());
                        out.accept(TcdexItems.GUARDIAN_EMBLEM.get());
                        out.accept(TcdexItems.ARTIFACT_FLOWER.get());
                        out.accept(TcdexItems.ARTIFACT_PLUME.get());
                        out.accept(TcdexItems.ARTIFACT_SANDS.get());
                        out.accept(TcdexItems.ARTIFACT_GOBLET.get());
                        out.accept(TcdexItems.ARTIFACT_CIRCLET.get());
                        out.accept(TcdexItems.ELEMENT_ENERGY_ORB.get());
                        out.accept(TcdexItems.LIGHT_ORB.get());
                    })
                    .build());

    private TcdexCreativeTabs() {
    }

    public static void register(IEventBus bus) {
        TABS.register(bus);
    }
}
