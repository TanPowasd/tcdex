package org.tp.tcdex.datagen;

import net.minecraft.data.PackOutput;
import net.minecraft.resources.ResourceLocation;
import net.minecraftforge.client.model.generators.ItemModelProvider;
import net.minecraftforge.common.data.ExistingFileHelper;
import org.tp.tcdex.Tcdex;

/**
 * 生成 {@code assets/tcdex/models/item/*.json}（均继承 {@code item/generated}）。
 *
 * <p><b>覆盖所有已注册物品</b>：旧实现只生成了 {@code my_love} 与 {@code light_essence}，
 * 于是能量球、光能微粒、5 件圣遗物在游戏里全部显示为「缺失模型」的紫黑方块。
 * 目前专用纹理尚未绘制，这些物品暂时复用现有纹理并在此集中标注，
 * 补齐纹理后只需替换 {@link #TEXTURE_*} 常量。</p>
 */
public class ModItemModelProvider extends ItemModelProvider {

    /** 现有纹理：占位/复用来源 */
    private static final String TEXTURE_MY_LOVE = "item/my_love";
    private static final String TEXTURE_EMBLEM = "item/guardian_emblem";
    private static final String TEXTURE_PRISM_INGOT = "item/prism_ingot";

    public ModItemModelProvider(PackOutput output, ExistingFileHelper helper) {
        super(output, Tcdex.MODID, helper);
    }

    @Override
    protected void registerModels() {
        generated("my_love", TEXTURE_MY_LOVE);
        // 光之精华：暂复用 my_love 纹理
        generated("light_essence", TEXTURE_MY_LOVE);
        generated("guardian_emblem", TEXTURE_EMBLEM);
        // 资源球：暂复用棱镜锭纹理
        generated("element_energy_orb", TEXTURE_PRISM_INGOT);
        generated("light_orb", TEXTURE_PRISM_INGOT);
        // 圣遗物 5 部位：暂复用守护者徽记纹理
        for (String slot : new String[]{"flower", "plume", "sands", "goblet", "circlet"}) {
            generated("artifact_" + slot, TEXTURE_EMBLEM);
        }
    }

    /** 生成一个继承 item/generated 的单层模型 */
    private void generated(String name, String texturePath) {
        singleTexture(name, mcLoc("item/generated"), "layer0",
                ResourceLocation.fromNamespaceAndPath(Tcdex.MODID, texturePath));
    }
}
