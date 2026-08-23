package org.tp.tcdex.element;

import com.google.gson.JsonElement;
import com.google.gson.JsonObject;
import com.google.gson.JsonParser;
import net.minecraft.core.registries.Registries;
import net.minecraft.core.particles.ParticleTypes;
import net.minecraft.resources.ResourceKey;
import net.minecraft.resources.ResourceLocation;
import net.minecraftforge.fml.loading.FMLPaths;
import org.tp.tcdex.api.TcdexElementAPI;

import java.io.IOException;
import java.nio.file.Files;
import java.nio.file.Path;
import java.util.List;
import java.util.stream.Stream;

/**
 * 自定义元素 JSON 加载器。
 *
 * <p>从 {@code config/tcdex-elements/*.json} 加载完整战斗链：
 * 元素定义、环境行为模板、关键词模板、破绽模板、爆发模板。</p>
 */
public final class CustomElementJsonLoader {

    private static final Path CONFIG_DIR = FMLPaths.CONFIGDIR.get().resolve("tcdex-elements");

    private CustomElementJsonLoader() {
    }

    public static void loadAll() {
        try {
            Files.createDirectories(CONFIG_DIR);
            try (Stream<Path> paths = Files.list(CONFIG_DIR)) {
                paths.filter(p -> p.toString().toLowerCase().endsWith(".json"))
                        .sorted()
                        .forEach(CustomElementJsonLoader::loadFile);
            }
        } catch (IOException e) {
            org.slf4j.LoggerFactory.getLogger(CustomElementJsonLoader.class)
                    .warn("Failed to load custom element json config", e);
        }
        // 让 JSON 新建的动态元素进入护盾/充能权重池
        ElementManager.refreshDynamicElementPools();
        ElementShieldManager.refreshDynamicElementPools();
    }

    private static void loadFile(Path path) {
        try {
            String content = Files.readString(path);
            JsonElement root = JsonParser.parseString(content);
            if (root.isJsonArray()) {
                for (JsonElement element : root.getAsJsonArray()) {
                    if (element.isJsonObject()) parse(element.getAsJsonObject(), path);
                }
            } else if (root.isJsonObject()) {
                JsonObject object = root.getAsJsonObject();
                if (object.has("elements") && object.get("elements").isJsonArray()) {
                    for (JsonElement element : object.getAsJsonArray("elements")) {
                        if (element.isJsonObject()) parse(element.getAsJsonObject(), path);
                    }
                } else {
                    parse(object, path);
                }
            }
        } catch (Exception e) {
            org.slf4j.LoggerFactory.getLogger(CustomElementJsonLoader.class)
                    .warn("Failed to parse custom element json: {}", path, e);
        }
    }

    private static void parse(JsonObject json, Path path) {
        String typeId = getString(json, "type", null);
        if (typeId == null || typeId.isBlank()) return;
        if ("kinetic".equalsIgnoreCase(typeId)) return;

        Element type = ElementManager.parseElement(typeId);
        ElementCategory category = parseCategory(getString(json, "category", null), type);

        // 阶段5：允许 JSON 创建全新的运行时元素身份
        if (type == null) {
            type = new Element(typeId, category);
            ElementRegistry.register(type);
        } else if (Elements.KINETIC.equals(type)) {
            return;
        }

        ElementDefinition def = ElementRegistry.get(type);

        CustomElement.Builder builder = CustomElement.builder(type, type.getId(), category)
                .displayName(getString(json, "displayName", type.getId()))
                .color(getInt(json, "color", def != null ? def.getColor() : 0xFFFFFFFF))
                .particle(parseParticle(getString(json, "particle", "cloud")))
                .stacksPerHit(getFloat(json, "stacksPerHit", def != null ? def.getStacksPerHit() : 1.0f))
                .stateDuration(getInt(json, "stateDuration", def != null ? def.getStateDuration() : 100))
                .doTPerStack(getFloat(json, "doTPerStack", def != null ? def.getDoTPerStack() : 0.0f))
                .auraPerHit(getFloat(json, "auraPerHit", def != null ? def.getAuraPerHit() : 1.0f))
                .chargeable(getBoolean(json, "chargeable", def != null && def.isChargeable()))
                .shieldWeight(getInt(json, "shieldWeight", def != null ? def.getShieldWeightDefault() : 1))
                .reactionParticipant(true);

        if (json.has("counter") && json.get("counter").isJsonPrimitive()) {
            Element counter = ElementManager.parseElement(getString(json, "counter", null));
            if (counter != null && !Elements.KINETIC.equals(counter)) builder.counter(counter);
        }
        if (json.has("keywords") && json.get("keywords").isJsonArray()) {
            for (JsonElement keyword : json.getAsJsonArray("keywords")) {
                builder.addKeyword(keyword.getAsString());
            }
        }

        TcdexElementAPI.registerCustomElement(builder.build());

        // 可选：显式指定 datapack 伤害类型；未指定时由 ElementDamageTypeRegistry 动态创建独立 DamageType
        if (json.has("damageType") && json.get("damageType").isJsonPrimitive()) {
            ResourceLocation damageTypeLoc = ResourceLocation.tryParse(json.get("damageType").getAsString());
            if (damageTypeLoc != null) {
                TcdexElementAPI.registerElementDamageType(type,
                        ResourceKey.create(Registries.DAMAGE_TYPE, damageTypeLoc));
            }
        }

        applyEnvironment(type, getString(json, "environment", ""));
        applyKeyword(type, getString(json, "keyword", ""));
        applyBreak(type, getString(json, "break", ""));
        applyBurst(type, getString(json, "burst", ""));
    }

    private static void applyEnvironment(Element type, String template) {
        if (template == null || template.isBlank() || "none".equalsIgnoreCase(template)) return;
        ElementBehavior behavior = switch (template.toLowerCase()) {
            case "fire", "solar" -> new ElementBehavior() {
                @Override public void onEnvironment(net.minecraft.server.level.ServerLevel level,
                                                    net.minecraft.core.BlockPos pos, Element element) {
                    for (net.minecraft.world.entity.LivingEntity e : nearby(level, pos)) e.setSecondsOnFire(2);
                }
            };
            case "slow", "stasis" -> new ElementBehavior() {
                @Override public void onEnvironment(net.minecraft.server.level.ServerLevel level,
                                                    net.minecraft.core.BlockPos pos, Element element) {
                    for (net.minecraft.world.entity.LivingEntity e : nearby(level, pos))
                        e.addEffect(new net.minecraft.world.effect.MobEffectInstance(
                                net.minecraft.world.effect.MobEffects.MOVEMENT_SLOWDOWN, 40, 1, false, true));
                }
            };
            case "wet", "tide" -> new ElementBehavior() {
                @Override public void onEnvironment(net.minecraft.server.level.ServerLevel level,
                                                    net.minecraft.core.BlockPos pos, Element element) {
                    for (net.minecraft.world.entity.LivingEntity e : nearby(level, pos))
                        org.tp.tcdex.modifier.elemental.IElementalEntity.of(e).addElementState(Elements.TIDE, 1, 60);
                }
            };
            case "weak", "void" -> new ElementBehavior() {
                @Override public void onEnvironment(net.minecraft.server.level.ServerLevel level,
                                                    net.minecraft.core.BlockPos pos, Element element) {
                    for (net.minecraft.world.entity.LivingEntity e : nearby(level, pos))
                        e.addEffect(new net.minecraft.world.effect.MobEffectInstance(
                                net.minecraft.world.effect.MobEffects.WEAKNESS, 40, 0, false, true));
                }
            };
            case "arc", "electric" -> new ElementBehavior() {
                @Override public void onEnvironment(net.minecraft.server.level.ServerLevel level,
                                                    net.minecraft.core.BlockPos pos, Element element) {
                    for (net.minecraft.world.entity.LivingEntity e : nearby(level, pos)) {
                        org.tp.tcdex.modifier.elemental.IElementalEntity.of(e).addElementState(Elements.ARC, 1, 60);
                        level.sendParticles(net.minecraft.core.particles.ParticleTypes.ELECTRIC_SPARK,
                                e.getX(), e.getY() + 1.0, e.getZ(), 4, 0.2, 0.2, 0.2, 0.01);
                    }
                }
            };
            case "pull", "mistflow" -> new ElementBehavior() {
                @Override public void onEnvironment(net.minecraft.server.level.ServerLevel level,
                                                    net.minecraft.core.BlockPos pos, Element element) {
                    net.minecraft.world.phys.Vec3 center = new net.minecraft.world.phys.Vec3(
                            pos.getX(), pos.getY(), pos.getZ());
                    for (net.minecraft.world.entity.LivingEntity e : nearby(level, pos)) {
                        net.minecraft.world.phys.Vec3 dir = center.subtract(e.position());
                        if (dir.lengthSqr() > 0.001) e.setDeltaMovement(e.getDeltaMovement().add(dir.normalize().scale(-0.1)));
                    }
                }
            };
            default -> new ElementBehavior() {
            };
        };
        ElementBehaviorRegistry.register(type, behavior);
    }

    private static void applyKeyword(Element type, String template) {
        if (template == null || template.isBlank() || "none".equalsIgnoreCase(template)) return;
        Element source = ElementManager.parseElement(template);
        if (source != null && !source.equals(type)) {
            ElementKeywordHandler original = ElementKeywordRegistry.get(source);
            ElementKeywordRegistry.register(type, new ElementKeywordHandler() {
                @Override public float modifyHurt(ElementKeywordContext context) {
                    return original.modifyHurt(context);
                }
                @Override public float onHurtEffect(ElementKeywordContext context) {
                    return original.onHurtEffect(context);
                }
            });
        }
    }

    private static void applyBreak(Element type, String template) {
        if (template == null || template.isBlank() || "none".equalsIgnoreCase(template)) return;
        Element source = ElementManager.parseElement(template);
        if (source != null && !source.equals(type)) {
            ElementBreakEffect original = ElementBreakEffectRegistry.get(source);
            ElementBreakEffectRegistry.register(type, new ElementBreakEffect() {
                @Override public void onBreakEnter(net.minecraft.world.level.Level level,
                                                   net.minecraft.world.entity.LivingEntity self, Element element) {
                    original.onBreakEnter(level, self, source);
                }
                @Override public void onBreakTick(net.minecraft.world.level.Level level,
                                                  net.minecraft.world.entity.LivingEntity self, Element element) {
                    original.onBreakTick(level, self, source);
                }
            });
        }
    }

    private static void applyBurst(Element type, String template) {
        if (template == null || template.isBlank() || "none".equalsIgnoreCase(template)) return;
        Element source = ElementManager.parseElement(template);
        if (source != null && !source.equals(type)) {
            ElementBurstEffect original = ElementBurstRegistry.get(source);
            ElementBurstRegistry.register(type, (level, player, targets, element) ->
                    original.execute(level, player, targets, source));
        }
    }

    private static List<net.minecraft.world.entity.LivingEntity> nearby(net.minecraft.server.level.ServerLevel level,
                                                                        net.minecraft.core.BlockPos pos) {
        return level.getEntitiesOfClass(net.minecraft.world.entity.LivingEntity.class,
                new net.minecraft.world.phys.AABB(pos).inflate(2.0),
                e -> e.isAlive() && !(e instanceof net.minecraft.world.entity.player.Player));
    }

    private static ElementCategory parseCategory(String value, Element fallback) {
        if (value != null && !value.isBlank()) {
            try { return ElementCategory.valueOf(value.toUpperCase()); }
            catch (IllegalArgumentException e) {
                // 无效分类：有回退元素则取原定义分类，否则默认中性
                return fallback != null ? ElementRegistry.getCategory(fallback) : ElementCategory.NEUTRAL;
            }
        }
        return fallback != null ? ElementRegistry.getCategory(fallback) : ElementCategory.NEUTRAL;
    }

    private static net.minecraft.core.particles.ParticleOptions parseParticle(String id) {
        return switch (id.toLowerCase()) {
            case "flame" -> ParticleTypes.FLAME;
            case "snow" -> ParticleTypes.SNOWFLAKE;
            case "spark" -> ParticleTypes.ELECTRIC_SPARK;
            case "soul" -> ParticleTypes.SCULK_SOUL;
            case "cloud" -> ParticleTypes.CLOUD;
            case "splash" -> ParticleTypes.SPLASH;
            case "endrod" -> ParticleTypes.END_ROD;
            case "firework" -> ParticleTypes.FIREWORK;
            case "smoke" -> ParticleTypes.SMOKE;
            default -> ParticleTypes.CLOUD;
        };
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
