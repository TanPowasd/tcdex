package org.tp.tcdex.integration.jei;

import mezz.jei.api.IModPlugin;
import mezz.jei.api.JeiPlugin;
import mezz.jei.api.constants.VanillaTypes;
import mezz.jei.api.runtime.IJeiRuntime;
import net.minecraft.resources.ResourceLocation;
import net.minecraft.world.item.ItemStack;
import org.tp.tcdex.core.TcdexConstants;
import org.tp.tcdex.core.registry.TcdexItems;

import java.util.List;

/**
 * JEI 软依赖插件：在运行期隐藏彩蛋物品 {@code my_love}（仅可通过指令获取）。
 */
@JeiPlugin
public final class TcdexJeiPlugin implements IModPlugin {

    public static final ResourceLocation UID = TcdexConstants.id("jei_plugin");

    @Override
    public ResourceLocation getPluginUid() {
        return UID;
    }

    @Override
    public void onRuntimeAvailable(IJeiRuntime jeiRuntime) {
        jeiRuntime.getIngredientManager().removeIngredientsAtRuntime(
                VanillaTypes.ITEM_STACK,
                List.of(new ItemStack(TcdexItems.MY_LOVE.get()))
        );
    }
}
