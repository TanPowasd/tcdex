package org.tp.tcdex.domain.chain;

import com.google.gson.JsonElement;
import com.google.gson.JsonObject;
import com.google.gson.JsonParser;
import net.minecraftforge.fml.loading.FMLPaths;
import org.slf4j.Logger;
import org.slf4j.LoggerFactory;
import org.tp.tcdex.api.chain.ChainTriggerTime;
import org.tp.tcdex.api.chain.ChordArchetype;
import org.tp.tcdex.api.chain.SignatureChord;
import org.tp.tcdex.api.chain.SignatureChordEffect;
import org.tp.tcdex.api.element.Element;
import org.tp.tcdex.api.element.ElementRegistry;
import org.tp.tcdex.api.reaction.ReactionType;

import java.io.IOException;
import java.nio.file.Files;
import java.nio.file.Path;
import java.util.ArrayList;
import java.util.List;
import java.util.Locale;
import java.util.stream.Stream;

/**
 * JSON 签名和弦曲目加载器（读取 {@code config/tcdex-chain/*.json}，支持精确序列、和弦原型匹配及旧版字段向下兼容）。
 */
public final class ChainJsonLoader {

    private static final Logger LOGGER = LoggerFactory.getLogger(ChainJsonLoader.class);
    private static final Path CONFIG_DIR = FMLPaths.CONFIGDIR.get().resolve("tcdex-chain");

    private ChainJsonLoader() {
    }

    public static void loadAll() {
        try {
            Files.createDirectories(CONFIG_DIR);
            try (Stream<Path> paths = Files.list(CONFIG_DIR)) {
                paths.filter(path -> path.toString().toLowerCase(Locale.ROOT).endsWith(".json"))
                        .sorted()
                        .forEach(ChainJsonLoader::loadFile);
            }
        } catch (IOException e) {
            LOGGER.warn("加载 config/tcdex-chain JSON 配置失败", e);
        }
    }

    private static void loadFile(Path path) {
        try {
            String content = Files.readString(path);
            JsonElement root = JsonParser.parseString(content);
            if (root.isJsonArray()) {
                int index = 0;
                for (JsonElement element : root.getAsJsonArray()) {
                    if (element.isJsonObject()) {
                        parseChord(element.getAsJsonObject(), path, index++);
                    }
                }
            } else if (root.isJsonObject()) {
                JsonObject object = root.getAsJsonObject();
                if (object.has("chords") && object.get("chords").isJsonArray()) {
                    int index = 0;
                    for (JsonElement element : object.getAsJsonArray("chords")) {
                        if (element.isJsonObject()) {
                            parseChord(element.getAsJsonObject(), path, index++);
                        }
                    }
                } else if (object.has("reactions") && object.get("reactions").isJsonArray()) {
                    int index = 0;
                    for (JsonElement element : object.getAsJsonArray("reactions")) {
                        if (element.isJsonObject()) {
                            parseChord(element.getAsJsonObject(), path, index++);
                        }
                    }
                } else {
                    parseChord(object, path, 0);
                }
            }
        } catch (Exception e) {
            LOGGER.warn("解析签名和弦 JSON 失败: {}", path, e);
        }
    }

    private static void parseChord(JsonObject json, Path path, int index) {
        String id = getString(json, "id", null);
        if (id == null || id.isBlank()) {
            String base = path.getFileName().toString().replace(".json", "");
            id = index == 0 ? base : base + "_" + index;
        }

        String displayName = getString(json, "displayName", getString(json, "name", ""));
        int color = parseColor(json, 0xFFFFD54F);
        int priority = getInt(json, "priority", 10);
        int minStage = getInt(json, "minStage", Math.min(4, Math.max(1, getInt(json, "minElements", 2))));
        ChordArchetype archetype = parseArchetype(getString(json, "archetype", null));
        List<Element> exactSequence = parseElements(json, "exactSequence");
        List<Element> contains = parseElements(json, "contains");
        List<Element> exclude = parseElements(json, "exclude");
        ChainTriggerTime[] triggerTimes = parseTriggerTimes(json);

        SignatureChord.Builder builder = SignatureChord.builder(id)
                .displayName(displayName)
                .color(color)
                .priority(priority)
                .minStage(minStage)
                .archetype(archetype)
                .exactSequence(exactSequence)
                .containsElements(contains)
                .excludeElements(exclude)
                .triggers(triggerTimes);

        if (json.has("effect") && json.get("effect").isJsonObject()) {
            builder.effect(parseEffect(json.getAsJsonObject("effect")));
        }

        SignatureChordRegistry.registerSignatureChord(builder.build());
    }

    private static SignatureChordEffect parseEffect(JsonObject json) {
        ReactionType type = parseReactionType(getString(json, "type", "DAMAGE"));
        float damage = getFloat(json, "damage", 0.0f);
        float radius = getFloat(json, "radius", 4.5f);
        int duration = getInt(json, "duration", 100);
        float intensity = getFloat(json, "intensity", 1.0f);
        boolean selfBuff = getBoolean(json, "selfBuff", true);
        boolean triggerReactions = getBoolean(json, "triggerReactions", false);
        return new SignatureChordEffect(type, damage, radius, duration, intensity, selfBuff, triggerReactions);
    }

    private static ChainTriggerTime[] parseTriggerTimes(JsonObject json) {
        if (!json.has("triggerTimes") || !json.get("triggerTimes").isJsonArray()) {
            return new ChainTriggerTime[] {
                    ChainTriggerTime.CHORD_RELEASE,
                    ChainTriggerTime.FINISHER
            };
        }
        List<ChainTriggerTime> result = new ArrayList<>();
        for (JsonElement element : json.getAsJsonArray("triggerTimes")) {
            String raw = element.getAsString().trim().toUpperCase(Locale.ROOT);
            switch (raw) {
                case "CHAIN_CHANGE", "NOTE_ENGRAVED" -> result.add(ChainTriggerTime.NOTE_ENGRAVED);
                case "DETONATE", "CHORD_RELEASE" -> result.add(ChainTriggerTime.CHORD_RELEASE);
                case "FINISHER" -> result.add(ChainTriggerTime.FINISHER);
                default -> {
                }
            }
        }
        return result.isEmpty()
                ? new ChainTriggerTime[] { ChainTriggerTime.CHORD_RELEASE, ChainTriggerTime.FINISHER }
                : result.toArray(new ChainTriggerTime[0]);
    }

    private static ChordArchetype parseArchetype(String raw) {
        if (raw == null || raw.isBlank()) {
            return null;
        }
        try {
            return ChordArchetype.valueOf(raw.trim().toUpperCase(Locale.ROOT));
        } catch (IllegalArgumentException e) {
            return null;
        }
    }

    private static int parseColor(JsonObject json, int fallback) {
        if (!json.has("color") || !json.get("color").isJsonPrimitive()) {
            return fallback;
        }
        JsonElement el = json.get("color");
        if (el.getAsJsonPrimitive().isNumber()) {
            return el.getAsInt() | 0xFF000000;
        }
        String text = el.getAsString().trim();
        if (text.startsWith("#")) {
            text = text.substring(1);
        } else if (text.startsWith("0x") || text.startsWith("0X")) {
            text = text.substring(2);
        }
        try {
            long parsed = Long.parseLong(text, 16);
            return text.length() <= 6 ? ((int) parsed | 0xFF000000) : (int) parsed;
        } catch (NumberFormatException e) {
            return fallback;
        }
    }

    private static ReactionType parseReactionType(String value) {
        try {
            return ReactionType.valueOf(value.trim().toUpperCase(Locale.ROOT));
        } catch (IllegalArgumentException e) {
            return ReactionType.DAMAGE;
        }
    }

    private static List<Element> parseElements(JsonObject json, String key) {
        List<Element> result = new ArrayList<>();
        if (json.has(key) && json.get(key).isJsonArray()) {
            for (JsonElement element : json.getAsJsonArray(key)) {
                Element parsed = ElementRegistry.getElement(element.getAsString());
                if (parsed != null) {
                    result.add(parsed);
                }
            }
        }
        return result;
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

    private static boolean getBoolean(JsonObject json, String key, boolean defaultValue) {
        return json.has(key) && json.get(key).isJsonPrimitive() ? json.get(key).getAsBoolean() : defaultValue;
    }
}
