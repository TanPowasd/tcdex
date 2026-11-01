package org.tp.tcdex.datagen;

import com.google.gson.JsonArray;
import com.google.gson.JsonObject;
import net.minecraft.data.CachedOutput;
import net.minecraft.data.DataProvider;
import net.minecraft.data.PackOutput;
import net.minecraft.resources.ResourceLocation;
import org.tp.tcdex.core.TcdexConstants;

import java.util.LinkedHashMap;
import java.util.Map;
import java.util.concurrent.CompletableFuture;

/**
 * 生成匠魂词条升级与拆解配方（附带 {@code forge:mod_loaded} 条件，未装 Tinkers 时自动跳过且零外部类依赖）。
 */
public final class ModRecipeProvider implements DataProvider {

    private final PackOutput output;

    public ModRecipeProvider(PackOutput output) {
        this.output = output;
    }

    @Override
    public CompletableFuture<?> run(CachedOutput cache) {
        Map<ResourceLocation, JsonObject> recipes = new LinkedHashMap<>();

        recipes.put(TcdexConstants.id("tools/modifiers/upgrade/eager_edge"),
                modifierUpgrade("tcdex:eager_edge", "minecraft:ender_pearl"));
        recipes.put(TcdexConstants.id("tools/modifiers/salvage/upgrade/eager_edge"),
                modifierSalvage("tcdex:eager_edge"));

        recipes.put(TcdexConstants.id("tools/modifiers/upgrade/elemental_mastery"),
                modifierUpgrade("tcdex:elemental_mastery", "minecraft:experience_bottle"));
        recipes.put(TcdexConstants.id("tools/modifiers/salvage/upgrade/elemental_mastery"),
                modifierSalvage("tcdex:elemental_mastery"));

        PackOutput.PathProvider pathProvider = output.createPathProvider(PackOutput.Target.DATA_PACK, "recipes");
        CompletableFuture<?>[] futures = recipes.entrySet().stream()
                .map(entry -> DataProvider.saveStable(cache, entry.getValue(), pathProvider.json(entry.getKey())))
                .toArray(CompletableFuture[]::new);
        return CompletableFuture.allOf(futures);
    }

    @Override
    public String getName() {
        return "TCDEX Modifier Recipes";
    }

    private static JsonObject meleeTools() {
        JsonObject subtracted = new JsonObject();
        subtracted.addProperty("tag", "tconstruct:modifiable/single_use");
        JsonObject base = new JsonObject();
        base.addProperty("tag", "tconstruct:modifiable/melee");
        JsonObject difference = new JsonObject();
        difference.addProperty("type", "forge:difference");
        difference.add("subtracted", subtracted);
        difference.add("base", base);
        return difference;
    }

    private static JsonObject modifierUpgrade(String modifierId, String ingredientItem) {
        JsonObject tools = meleeTools();
        JsonObject input = new JsonObject();
        input.addProperty("item", ingredientItem);
        JsonObject slots = new JsonObject();
        slots.addProperty("upgrades", 1);
        JsonObject json = new JsonObject();
        json.addProperty("type", "tconstruct:modifier");
        json.addProperty("allow_crystal", true);
        json.add("inputs", jsonArray(input));
        json.addProperty("level", 1);
        json.addProperty("result", modifierId);
        json.add("slots", slots);
        json.add("tools", tools);
        addTinkersCondition(json);
        return json;
    }

    private static JsonObject modifierSalvage(String modifierId) {
        JsonObject tools = meleeTools();
        JsonObject slots = new JsonObject();
        slots.addProperty("upgrades", 1);
        JsonObject json = new JsonObject();
        json.addProperty("type", "tconstruct:modifier_salvage");
        json.addProperty("modifier", modifierId);
        json.add("slots", slots);
        json.add("tools", tools);
        addTinkersCondition(json);
        return json;
    }

    private static void addTinkersCondition(JsonObject json) {
        JsonArray conditions = new JsonArray();
        JsonObject condition = new JsonObject();
        condition.addProperty("type", "forge:mod_loaded");
        condition.addProperty("modid", "tconstruct");
        conditions.add(condition);
        json.add("conditions", conditions);
    }

    private static JsonArray jsonArray(JsonObject... elements) {
        JsonArray arr = new JsonArray();
        for (JsonObject element : elements) {
            arr.add(element);
        }
        return arr;
    }
}
