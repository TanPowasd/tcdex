package org.tp.tcdex.element;

import net.minecraft.resources.ResourceLocation;
import net.minecraft.world.entity.LivingEntity;
import net.minecraftforge.registries.ForgeRegistries;
import org.tp.tcdex.api.IElementShieldProvider;

import java.util.ArrayList;
import java.util.HashMap;
import java.util.HashSet;
import java.util.List;
import java.util.Map;
import java.util.Set;

/**
 * 元素护盾管理。
 *
 * <p>负责护盾破盾效率、护盾黑名单、护盾提供器、护盾生成权重、多层护盾随机。</p>
 */
public final class ElementShieldManager {

    private static final Map<String, Map<String, Float>> SHIELD_EFFICIENCY_TABLE = new HashMap<>();

    private static final float DEFAULT_SAME_EFFICIENCY = 0.5f;
    private static final float DEFAULT_COUNTER_EFFICIENCY = 3.0f;
    private static final float DEFAULT_REVERSE_EFFICIENCY = 0.25f;
    private static final float DEFAULT_NEUTRAL_EFFICIENCY = 1.0f;

    /** 动能护盾：动能攻击匹配磨损效率 */
    private static final float KINETIC_SHIELD_MATCH_EFFICIENCY = 3.0f;
    /** 动能护盾：元素攻击磨损效率（元素对动能盾效果差） */
    private static final float KINETIC_SHIELD_ELEMENT_EFFICIENCY = 0.5f;

    private static final Set<String> SHIELD_BLACKLIST = new HashSet<>();

    /** 护盾生成权重（运行时表；兜底默认值来自注册表定义的 shieldWeight 字段） */
    private static final Map<Element, Integer> SHIELD_WEIGHTS = new HashMap<>();

    static {
        for (Element type : ElementRegistry.allElements()) {
            SHIELD_WEIGHTS.put(type, defaultShieldWeight(type));
        }
    }

    /** 配置缺省该元素时的兜底权重：取元素定义中的默认值（棱镜定义默认 0 = Boss 专属） */
    private static int defaultShieldWeight(Element type) {
        ElementDefinition definition = ElementRegistry.get(type);
        return definition == null ? 1 : definition.getShieldWeightDefault();
    }

    private static final List<IElementShieldProvider> SHIELD_PROVIDERS = new ArrayList<>();

    static {
        registerShieldProvider(entity -> {
            ResourceLocation key = ForgeRegistries.ENTITY_TYPES.getKey(entity.getType());
            if (key != null && ("minecraft:wither".equals(key.toString()) || "minecraft:ender_dragon".equals(key.toString()))) {
                return Elements.PRISM;
            }
            return null;
        });
    }

    private ElementShieldManager() {
    }

    public static void reloadShieldEfficiencyTable(List<? extends String> entries) {
        SHIELD_EFFICIENCY_TABLE.clear();
        if (entries == null) {
            return;
        }
        for (String entry : entries) {
            if (entry == null) {
                continue;
            }
            String trimmed = entry.trim();
            int eq = trimmed.lastIndexOf('=');
            if (eq <= 0 || eq == trimmed.length() - 1) {
                continue;
            }
            String pair = trimmed.substring(0, eq).trim();
            String value = trimmed.substring(eq + 1).trim();
            int colon = pair.indexOf(':');
            if (colon <= 0 || colon == pair.length() - 1) {
                continue;
            }
            String shieldId = pair.substring(0, colon).trim();
            String attackId = pair.substring(colon + 1).trim();
            try {
                float multiplier = Float.parseFloat(value);
                SHIELD_EFFICIENCY_TABLE.computeIfAbsent(shieldId, k -> new HashMap<>())
                        .put(attackId, Math.max(0.0f, multiplier));
            } catch (NumberFormatException ignored) {
                // 忽略无法解析的行
            }
        }
    }

    public static float getShieldEfficiency(Element shield, Element attack) {
        return getShieldEfficiency(shield, attack, true);
    }

    public static float getShieldEfficiency(Element shield, Element attack, boolean allowCounter) {
        String shieldId = shield.getId();
        String attackId = attack != null ? attack.getId() : "kinetic";
        Map<String, Float> map = SHIELD_EFFICIENCY_TABLE.get(shieldId);
        if (map != null) {
            Float explicit = map.get(attackId);
            if (explicit != null) {
                return explicit;
            }
        }
        // 动能护盾特殊规则：被动能攻击高效磨损（匹配 ×3），被元素攻击缓慢磨损（×0.5）；
        // 棱镜攻击不经过本分支（调用方对棱镜固定匹配效率）
        if (Elements.KINETIC.equals(shield)) {
            return attack == null ? KINETIC_SHIELD_MATCH_EFFICIENCY : KINETIC_SHIELD_ELEMENT_EFFICIENCY;
        }
        if (attack == null) {
            return DEFAULT_NEUTRAL_EFFICIENCY;
        }
        if (shield.equals(attack)) {
            return DEFAULT_SAME_EFFICIENCY;
        }
        if (allowCounter && ElementManager.isCounterElement(shield, attack)) {
            return DEFAULT_COUNTER_EFFICIENCY;
        }
        if (allowCounter && ElementManager.isCounterElement(attack, shield)) {
            return DEFAULT_REVERSE_EFFICIENCY;
        }
        return DEFAULT_NEUTRAL_EFFICIENCY;
    }

    public static void reloadShieldConfig(List<? extends String> blacklist, Map<Element, Integer> weights) {
        SHIELD_BLACKLIST.clear();
        if (blacklist != null) {
            SHIELD_BLACKLIST.addAll(blacklist);
        }
        SHIELD_WEIGHTS.clear();
        if (weights != null && !weights.isEmpty()) {
            SHIELD_WEIGHTS.putAll(weights);
        }
        // 兜底：未配置的元素取其定义中的默认护盾权重（护盾池不硬排除任何元素类型）
        for (Element type : ElementRegistry.allElements()) {
            SHIELD_WEIGHTS.putIfAbsent(type, defaultShieldWeight(type));
        }
    }

    public static void registerShieldProvider(IElementShieldProvider provider) {
        if (provider != null && !SHIELD_PROVIDERS.contains(provider)) {
            SHIELD_PROVIDERS.add(provider);
        }
    }

    public static Element getProviderShieldElement(LivingEntity entity) {
        for (IElementShieldProvider provider : SHIELD_PROVIDERS) {
            Element element = provider.getShieldElement(entity);
            if (element != null) {
                return element;
            }
        }
        return null;
    }

    public static void addShieldBlacklist(String entityId) {
        SHIELD_BLACKLIST.add(entityId);
    }

    public static void removeShieldBlacklist(String entityId) {
        SHIELD_BLACKLIST.remove(entityId);
    }

    public static boolean isShieldBlacklisted(String entityId) {
        return SHIELD_BLACKLIST.contains(entityId);
    }

    public static boolean isShieldBlacklisted(LivingEntity entity) {
        ResourceLocation key = ForgeRegistries.ENTITY_TYPES.getKey(entity.getType());
        return key != null && SHIELD_BLACKLIST.contains(key.toString());
    }

    public static void setShieldWeight(Element element, int weight) {
        SHIELD_WEIGHTS.put(element, Math.max(0, weight));
    }

    public static Map<Element, Integer> getShieldWeights() {
        return new HashMap<>(SHIELD_WEIGHTS);
    }

    public static Element rollShieldElement(net.minecraft.util.RandomSource random) {
        return ElementWeightHelper.weightedRoll(random, SHIELD_WEIGHTS);
    }

    /** 新动态元素注册后刷新护盾默认权重（JSON/API 新建元素调用） */
    public static void refreshDynamicElementPools() {
        for (Element type : ElementRegistry.allElements()) {
            SHIELD_WEIGHTS.putIfAbsent(type, defaultShieldWeight(type));
        }
    }

    public static Element rollShieldElement(net.minecraft.util.RandomSource random, Element boosted) {
        if (boosted == null) {
            return rollShieldElement(random);
        }
        Map<Element, Integer> weights = new HashMap<>(SHIELD_WEIGHTS);
        Integer weight = weights.get(boosted);
        if (weight != null && weight > 0) {
            weights.put(boosted, weight * 2);
        }
        return ElementWeightHelper.weightedRoll(random, weights);
    }
}
