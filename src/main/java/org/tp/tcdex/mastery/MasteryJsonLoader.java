package org.tp.tcdex.mastery;

import com.google.gson.JsonArray;
import com.google.gson.JsonElement;
import com.google.gson.JsonObject;
import com.google.gson.JsonParser;
import net.minecraftforge.fml.loading.FMLPaths;
import org.tp.tcdex.element.Element;
import org.tp.tcdex.element.ElementManager;

import java.io.IOException;
import java.nio.file.Files;
import java.nio.file.Path;
import java.util.ArrayList;
import java.util.List;
import java.util.stream.Stream;

/**
 * 元素精通树 JSON 加载器。
 *
 * <p>从 {@code config/tcdex-mastery/*.json} 加载自定义/覆盖精通树节点。</p>
 */
public final class MasteryJsonLoader {

    private static final Path CONFIG_DIR = FMLPaths.CONFIGDIR.get().resolve("tcdex-mastery");

    private MasteryJsonLoader() {
    }

    public static void loadAll() {
        try {
            Files.createDirectories(CONFIG_DIR);
            try (Stream<Path> paths = Files.list(CONFIG_DIR)) {
                paths.filter(p -> p.toString().toLowerCase().endsWith(".json"))
                        .sorted()
                        .forEach(MasteryJsonLoader::loadFile);
            }
        } catch (IOException e) {
            org.slf4j.LoggerFactory.getLogger(MasteryJsonLoader.class)
                    .warn("Failed to load custom mastery json config", e);
        }
    }

    private static void loadFile(Path path) {
        try {
            String content = Files.readString(path);
            JsonElement root = JsonParser.parseString(content);
            if (!root.isJsonObject()) {
                return;
            }
            JsonObject object = root.getAsJsonObject();
            String elementId = getString(object, "element", null);
            if (elementId == null || elementId.isBlank()) {
                return;
            }
            Element element = ElementManager.parseElement(elementId);
            if (element == null) {
                return;
            }
            JsonArray nodes = object.has("nodes") && object.get("nodes").isJsonArray()
                    ? object.getAsJsonArray("nodes") : new JsonArray();
            List<ElementMasteryNode> list = new ArrayList<>();
            for (JsonElement nodeEl : nodes) {
                if (!nodeEl.isJsonObject()) {
                    continue;
                }
                JsonObject nodeObj = nodeEl.getAsJsonObject();
                String id = getString(nodeObj, "id", null);
                String branch = getString(nodeObj, "branch", "OFFENSE");
                int tier = getInt(nodeObj, "tier", 1);
                String name = getString(nodeObj, "name", id);
                String description = getString(nodeObj, "description", name);
                String bonus = getString(nodeObj, "bonus", "REACTION_DAMAGE");
                float value = getFloat(nodeObj, "value", 0.05f);
                float xpCost = getFloat(nodeObj, "xpCost", 50);
                if (id == null || id.isBlank()) {
                    continue;
                }
                MasteryBonusType type;
                try {
                    type = MasteryBonusType.valueOf(bonus.toUpperCase());
                } catch (IllegalArgumentException e) {
                    type = MasteryBonusType.REACTION_DAMAGE;
                }
                list.add(new ElementMasteryNode(id, element, branch, tier, name, description, type, value, xpCost));
            }
            if (!list.isEmpty()) {
                ElementMasteryTreeRegistry.registerTree(element, list);
            }
        } catch (Exception e) {
            org.slf4j.LoggerFactory.getLogger(MasteryJsonLoader.class)
                    .warn("Failed to parse mastery json: {}", path, e);
        }
    }

    private static String getString(JsonObject json, String key, String defaultValue) {
        return json.has(key) && json.get(key).isJsonPrimitive() ? json.get(key).getAsString() : defaultValue;
    }

    private static int getInt(JsonObject json, String key, int defaultValue) {
        return json.has(key) && json.get(key).isJsonPrimitive() ? json.get(key).getAsInt() : defaultValue;
    }

    private static float getFloat(JsonObject json, String key, float defaultValue) {
        return json.has(key) && json.get(key).isJsonPrimitive() ? json.get(key).getAsFloat() : defaultValue;
    }
}
