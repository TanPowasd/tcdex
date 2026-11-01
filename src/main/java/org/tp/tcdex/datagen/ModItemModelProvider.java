package org.tp.tcdex.datagen;

import net.minecraft.data.PackOutput;
import net.minecraftforge.client.model.generators.ItemModelProvider;
import net.minecraftforge.common.data.ExistingFileHelper;
import org.tp.tcdex.core.TcdexConstants;

/**
 * 生成全部 10 个注册物品的模型（{@code assets/tcdex/models/item/*.json}）。
 */
public final class ModItemModelProvider extends ItemModelProvider {

    private static final String TEXTURE_MY_LOVE = "item/my_love";
    private static final String TEXTURE_EMBLEM = "item/guardian_emblem";
    private static final String TEXTURE_PRISM_INGOT = "item/prism_ingot";

    public ModItemModelProvider(PackOutput output, ExistingFileHelper helper) {
        super(output, TcdexConstants.MODID, helper);
    }

    @Override
    protected void registerModels() {
        generated("my_love", TEXTURE_MY_LOVE);
        generated("light_essence", TEXTURE_MY_LOVE);
        generated("guardian_emblem", TEXTURE_EMBLEM);
        generated("element_energy_orb", TEXTURE_PRISM_INGOT);
        generated("light_orb", TEXTURE_PRISM_INGOT);
        for (String slot : new String[]{"flower", "plume", "sands", "goblet", "circlet"}) {
            generated("artifact_" + slot, TEXTURE_EMBLEM);
        }
    }

    private void generated(String name, String texturePath) {
        singleTexture(name, mcLoc("item/generated"), "layer0", TcdexConstants.id(texturePath));
    }
}
