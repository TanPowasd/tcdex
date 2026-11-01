package org.tp.tcdex.datagen;

import net.minecraft.core.HolderLookup;
import net.minecraft.core.RegistryAccess;
import net.minecraft.core.registries.BuiltInRegistries;
import net.minecraft.data.DataGenerator;
import net.minecraft.data.PackOutput;
import net.minecraftforge.common.data.ExistingFileHelper;
import net.minecraftforge.data.event.GatherDataEvent;

import java.util.concurrent.CompletableFuture;

/**
 * TCDEX 数据生成入口（{@code ./gradlew runData}）。
 */
public final class ModDataGen {

    private ModDataGen() {
    }

    public static void gatherData(GatherDataEvent event) {
        DataGenerator gen = event.getGenerator();
        PackOutput output = gen.getPackOutput();
        ExistingFileHelper helper = event.getExistingFileHelper();

        CompletableFuture<HolderLookup.Provider> lookup = event.getLookupProvider()
                .thenApply(provider -> ModDamageTypeProvider.BUILDER.buildPatch(
                        RegistryAccess.fromRegistryOfRegistries(BuiltInRegistries.REGISTRY), provider));

        // 服务端数据包
        gen.addProvider(event.includeServer(), new ModDamageTypeProvider(output, lookup));
        gen.addProvider(event.includeServer(), new ModDamageTypeTagsProvider(output, lookup, helper));
        gen.addProvider(event.includeServer(), new ModRecipeProvider(output));

        // 客户端资源包
        gen.addProvider(event.includeClient(), new ModLanguageProvider(output, "en_us"));
        gen.addProvider(event.includeClient(), new ModLanguageProvider(output, "zh_cn"));
        gen.addProvider(event.includeClient(), new ModItemModelProvider(output, helper));
    }
}
