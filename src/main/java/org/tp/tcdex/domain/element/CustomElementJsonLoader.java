package org.tp.tcdex.domain.element;

import com.google.gson.JsonElement;
import com.google.gson.JsonObject;
import com.google.gson.JsonParser;
import net.minecraft.core.particles.ParticleOptions;
import net.minecraft.core.particles.ParticleTypes;
import net.minecraft.core.registries.Registries;
import net.minecraft.resources.ResourceKey;
import net.minecraft.resources.ResourceLocation;
import net.minecraft.world.effect.MobEffectInstance;
import net.minecraft.world.effect.MobEffects;
import net.minecraft.world.entity.LivingEntity;
import net.minecraft.world.level.Level;
import net.minecraft.world.phys.Vec3;
import net.minecraftforge.fml.loading.FMLPaths;
import org.slf4j.Logger;
import org.slf4j.LoggerFactory;
import org.tp.tcdex.api.element.Element;
import org.tp.tcdex.api.element.ElementCategory;
import org.tp.tcdex.api.element.ElementDefinition;
import org.tp.tcdex.api.element.ElementRegistry;
import org.tp.tcdex.api.element.Elements;
import org.tp.tcdex.domain.damage.TcdexDamageTypes;
import org.tp.tcdex.state.entity.ElementalEntityAccess;

import javax.annotation.Nullable;
import java.io.IOException;
import java.nio.file.Files;
import java.nio.file.Path;
import java.util.Locale;
import java.util.stream.Stream;

/**
 * 自定义元素 JSON 加载器（100% 兼容 {@code config/tcdex-elements/*.json} Schema）。
 */
public final class CustomElementJsonLoader {

    private static final Logger LOGGER = LoggerFactory.getLogger(CustomElementJsonLoader.class);
    private static final Path CONFIG_DIR = FMLPaths.CONFIGDIR.get().resolve("tcdex-elements");

    private CustomElementJsonLoader() {
    }

    public static void loadAll() {
        try {
            Files.createDirectories(CONFIG_DIR);
            try (Stream<Path> paths = Files.list(CONFIG_DIR)) {
                paths.filter(p -> p.toString().toLowerCase(Locale.ROOT).endsWith(".json"))
                        .sorted()
                        .forEach(CustomElementJsonLoader::loadFile);
            }
        } catch (IOException e) {
            LOGGER.warn("Failed to load custom element json config", e);
        }
    }

    private static void loadFile(Path path) {
        try {
            String content = Files.readString(path);
            JsonElement root = JsonParser.parseString(content);
            if (root.isJsonArray()) {
                for (JsonElement element : root.getAsJsonArray()) {
                    if (element.isJsonObject()) {
                        parse(element.getAsJsonObject());
                    }
                }
            } else if (root.isJsonObject()) {
                JsonObject object = root.getAsJsonObject();
                if (object.has("elements") && object.get("elements").isJsonArray()) {
                    for (JsonElement element : object.getAsJsonArray("elements")) {
                        if (element.isJsonObject()) {
                            parse(element.getAsJsonObject());
                        }
                    }
                } else {
                    parse(object);
                }
            }
        } catch (Exception e) {
            LOGGER.warn("Failed to parse custom element json: {}", path, e);
        }
    }

    private static void parse(JsonObject json) {
        String typeId = getString(json, "type", null);
        if (typeId == null || typeId.isBlank() || "kinetic".equalsIgnoreCase(typeId)) {
            return;
        }
        String normalizedId = typeId.trim().toLowerCase(Locale.ROOT);
        Element existing = ElementRegistry.getElement(normalizedId);
        ElementCategory category = parseCategory(getString(json, "category", null), existing);

        Element type = existing != null ? existing : ElementRegistry.registerNew(normalizedId, category);
        if (Elements.KINETIC.equals(type)) {
            return;
        }

        ElementDefinition prev = ElementRegistry.get(type);
        ElementDefinition.Builder builder = ElementDefinition.builder(type, type.id(), category)
                .displayName(getString(json, "displayName", prev != null ? prev.displayName() : type.id()))
                .color(getInt(json, "color", prev != null ? prev.color() : 0xFFFFFFFF))
                .particle(parseParticle(getString(json, "particle", null), prev))
                .stacksPerHit(getFloat(json, "stacksPerHit", prev != null ? prev.stacksPerHit() : 1.0f))
                .stateDuration(getInt(json, "stateDuration", prev != null ? prev.stateDuration() : 100))
                .doTPerStack(getFloat(json, "doTPerStack", prev != null ? prev.doTPerStack() : 0.0f))
                .auraPerHit(getFloat(json, "auraPerHit", prev != null ? prev.auraPerHit() : 1.0f))
                .chargeable(getBoolean(json, "chargeable", prev == null || prev.chargeable()))
                .shieldWeight(getInt(json, "shieldWeight", prev != null ? prev.shieldWeight() : 1))
                .reactionParticipant(true);

        if (json.has("counter") && json.get("counter").isJsonPrimitive()) {
            Element counter = ElementRegistry.getElement(getString(json, "counter", null));
            if (counter != null && !Elements.KINETIC.equals(counter)) {
                builder.counter(counter);
            }
        } else if (prev != null && prev.counter() != null) {
            builder.counter(prev.counter());
        }

        if (json.has("keywords") && json.get("keywords").isJsonArray()) {
            for (JsonElement kw : json.getAsJsonArray("keywords")) {
                if (kw.isJsonPrimitive()) {
                    builder.addKeyword(kw.getAsString());
                }
            }
        } else if (prev != null) {
            builder.replaceKeywords(prev.keywords());
        }

        ElementRegistry.register(builder.build());

        if (json.has("damageType") && json.get("damageType").isJsonPrimitive()) {
            ResourceLocation loc = ResourceLocation.tryParse(json.get("damageType").getAsString());
            if (loc != null) {
                TcdexDamageTypes.registerElementDamageType(type, ResourceKey.create(Registries.DAMAGE_TYPE, loc));
            }
        }

        applyEnvironment(type, getString(json, "environment", ""));
        applyKeyword(type, getString(json, "keyword", ""));
        applyBreak(type, getString(json, "break", ""));
        applyBurst(type, getString(json, "burst", ""));
    }

    private static void applyEnvironment(Element type, String template) {
        if (template == null || template.isBlank() || "none".equalsIgnoreCase(template)) {
            return;
        }
        ElementEnvironmentRegistry.EnvironmentHandler handler = switch (template.toLowerCase(Locale.ROOT)) {
            case "fire", "solar" -> (level, pos, el) -> {
                for (LivingEntity e : ElementEnvironmentRegistry.nearbyTargets(level, pos)) {
                    e.setSecondsOnFire(2);
                }
            };
            case "slow", "stasis" -> (level, pos, el) -> {
                for (LivingEntity e : ElementEnvironmentRegistry.nearbyTargets(level, pos)) {
                    e.addEffect(new MobEffectInstance(MobEffects.MOVEMENT_SLOWDOWN, 40, 1, false, true));
                }
            };
            case "wet", "tide" -> (level, pos, el) -> {
                for (LivingEntity e : ElementEnvironmentRegistry.nearbyTargets(level, pos)) {
                    ElementalEntityAccess.of(e).addElementState(Elements.TIDE, 1.0f, 60);
                }
            };
            case "weak", "void" -> (level, pos, el) -> {
                for (LivingEntity e : ElementEnvironmentRegistry.nearbyTargets(level, pos)) {
                    e.addEffect(new MobEffectInstance(MobEffects.WEAKNESS, 40, 0, false, true));
                }
            };
            case "arc", "electric" -> (level, pos, el) -> {
                for (LivingEntity e : ElementEnvironmentRegistry.nearbyTargets(level, pos)) {
                    ElementalEntityAccess.of(e).addElementState(Elements.ARC, 1.0f, 60);
                    level.sendParticles(ParticleTypes.ELECTRIC_SPARK,
                            e.getX(), e.getY() + 1.0, e.getZ(), 4, 0.2, 0.2, 0.2, 0.01);
                }
            };
            case "pull", "mistflow" -> (level, pos, el) -> {
                Vec3 center = new Vec3(pos.getX() + 0.5, pos.getY() + 0.5, pos.getZ() + 0.5);
                for (LivingEntity e : ElementEnvironmentRegistry.nearbyTargets(level, pos)) {
                    Vec3 dir = center.subtract(e.position());
                    if (dir.lengthSqr() > 0.001) {
                        e.setDeltaMovement(e.getDeltaMovement().add(dir.normalize().scale(-0.1)));
                    }
                }
            };
            default -> null;
        };
        if (handler != null) {
            ElementEnvironmentRegistry.register(type, handler);
        }
    }

    private static void applyKeyword(Element type, String template) {
        if (template == null || template.isBlank() || "none".equalsIgnoreCase(template)) {
            return;
        }
        Element source = ElementRegistry.getElement(template.trim().toLowerCase(Locale.ROOT));
        if (source != null && !source.equals(type)) {
            ElementKeywordRegistry.KeywordHandler original = ElementKeywordRegistry.get(source);
            ElementKeywordRegistry.register(type, new ElementKeywordRegistry.KeywordHandler() {
                @Override
                public float modifyHurt(ElementKeywordRegistry.KeywordContext context) {
                    return original.modifyHurt(context);
                }

                @Override
                public float onHurtEffect(ElementKeywordRegistry.KeywordContext context) {
                    return original.onHurtEffect(context);
                }
            });
        }
    }

    private static void applyBreak(Element type, String template) {
        if (template == null || template.isBlank() || "none".equalsIgnoreCase(template)) {
            return;
        }
        Element source = ElementRegistry.getElement(template.trim().toLowerCase(Locale.ROOT));
        if (source != null && !source.equals(type)) {
            ElementBreakEffectRegistry.BreakEffect original = ElementBreakEffectRegistry.get(source);
            ElementBreakEffectRegistry.register(type, new ElementBreakEffectRegistry.BreakEffect() {
                @Override
                public void onBreakEnter(Level level, LivingEntity self, Element element) {
                    original.onBreakEnter(level, self, source);
                }

                @Override
                public void onBreakTick(Level level, LivingEntity self, Element element) {
                    original.onBreakTick(level, self, source);
                }
            });
        }
    }

    private static void applyBurst(Element type, String template) {
        if (template == null || template.isBlank() || "none".equalsIgnoreCase(template)) {
            return;
        }
        Element source = ElementRegistry.getElement(template.trim().toLowerCase(Locale.ROOT));
        if (source != null && !source.equals(type)) {
            ElementBurstRegistry.BurstEffect original = ElementBurstRegistry.get(source);
            ElementBurstRegistry.register(type, (level, player, targets, element) ->
                    original.execute(level, player, targets, source));
        }
    }

    private static ElementCategory parseCategory(@Nullable String value, @Nullable Element fallback) {
        if (value != null && !value.isBlank()) {
            try {
                return ElementCategory.valueOf(value.trim().toUpperCase(Locale.ROOT));
            } catch (IllegalArgumentException ignored) {
            }
        }
        return fallback != null ? ElementRegistry.getCategory(fallback) : ElementCategory.NEUTRAL;
    }

    private static ParticleOptions parseParticle(@Nullable String id, @Nullable ElementDefinition prev) {
        if (id == null || id.isBlank()) {
            return prev != null ? prev.particle() : ParticleTypes.CLOUD;
        }
        return switch (id.trim().toLowerCase(Locale.ROOT)) {
            case "flame" -> ParticleTypes.FLAME;
            case "snow" -> ParticleTypes.SNOWFLAKE;
            case "spark" -> ParticleTypes.ELECTRIC_SPARK;
            case "soul" -> ParticleTypes.SCULK_SOUL;
            case "enchant" -> ParticleTypes.ENCHANT;
            case "cloud" -> ParticleTypes.CLOUD;
            case "splash" -> ParticleTypes.SPLASH;
            case "endrod" -> ParticleTypes.END_ROD;
            case "firework" -> ParticleTypes.FIREWORK;
            case "smoke" -> ParticleTypes.SMOKE;
            default -> ParticleTypes.CLOUD;
        };
    }

    @Nullable
    private static String getString(JsonObject json, String key, @Nullable String defaultValue) {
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
