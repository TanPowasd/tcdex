package org.tp.tcdex.element;

import net.minecraft.resources.ResourceLocation;
import net.minecraft.world.entity.LivingEntity;
import net.minecraftforge.registries.ForgeRegistries;
import org.tp.tcdex.api.IElementShieldProvider;

import java.util.HashMap;
import java.util.HashSet;
import java.util.List;
import java.util.Map;
import java.util.Set;
import java.util.concurrent.CopyOnWriteArrayList;

/**
 * 元素护盾管理。
 *
 * <p>负责护盾破盾效率、护盾黑名单、护盾提供器、护盾生成权重、多层护盾随机。</p>
 *
 * <p><b>并发模型</b>：{@code reload*} 由 {@code Config.onLoad} 调用，可能来自
 * Forge 的配置文件监视线程；读侧（破盾结算、护盾随机）在游戏线程。因此所有配置表
 * 都是<b>不可变快照</b>，重载时本地建好再一次性换入 volatile 字段。
 * 旧实现直接 {@code clear()} + {@code put} 改共享 HashMap——与读侧并发时
 * {@code weightedRoll} 迭代 entrySet 会抛 {@code ConcurrentModificationException}，
 * {@code get} 撞上扩容会读到 null（破盾效率静默退化为默认值）。</p>
 */
public final class ElementShieldManager {

    /** 破盾效率表（不可变快照：护盾元素 id → 攻击元素 id → 倍率） */
    private static volatile Map<String, Map<String, Float>> shieldEfficiencyTable = Map.of();

    private static final float DEFAULT_SAME_EFFICIENCY = 0.5f;
    private static final float DEFAULT_COUNTER_EFFICIENCY = 3.0f;
    private static final float DEFAULT_REVERSE_EFFICIENCY = 0.25f;
    private static final float DEFAULT_NEUTRAL_EFFICIENCY = 1.0f;

    /** 动能护盾：动能攻击匹配磨损效率 */
    private static final float KINETIC_SHIELD_MATCH_EFFICIENCY = 3.0f;
    /** 动能护盾：元素攻击磨损效率（元素对动能盾效果差） */
    private static final float KINETIC_SHIELD_ELEMENT_EFFICIENCY = 0.5f;

    /** 护盾黑名单（不可变快照） */
    private static volatile Set<String> shieldBlacklist = Set.of();

    /** 护盾生成权重（不可变快照；兜底默认值来自注册表定义的 shieldWeight 字段） */
    private static volatile Map<Element, Integer> shieldWeights = buildDefaultWeights();

    /** 配置缺省该元素时的兜底权重：取元素定义中的默认值（棱镜定义默认 0 = Boss 专属） */
    private static int defaultShieldWeight(Element type) {
        ElementDefinition definition = ElementRegistry.get(type);
        return definition == null ? 1 : definition.getShieldWeightDefault();
    }

    private static Map<Element, Integer> buildDefaultWeights() {
        Map<Element, Integer> weights = new HashMap<>();
        for (Element type : ElementRegistry.allElements()) {
            weights.put(type, defaultShieldWeight(type));
        }
        return Map.copyOf(weights);
    }

    /**
     * 护盾提供器列表：附属 mod 在（并行的）mod 初始化阶段注册，游戏线程迭代。
     * 用 {@link CopyOnWriteArrayList} 保证「注册 × 迭代」并发安全。
     */
    private static final List<IElementShieldProvider> SHIELD_PROVIDERS = new CopyOnWriteArrayList<>();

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
        if (entries == null) {
            shieldEfficiencyTable = Map.of();
            return;
        }
        Map<String, Map<String, Float>> next = new HashMap<>();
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
                next.computeIfAbsent(shieldId, k -> new HashMap<>())
                        .put(attackId, Math.max(0.0f, multiplier));
            } catch (NumberFormatException ignored) {
                // 忽略无法解析的行
            }
        }
        shieldEfficiencyTable = next;
    }

    public static float getShieldEfficiency(Element shield, Element attack) {
        return getShieldEfficiency(shield, attack, true);
    }

    public static float getShieldEfficiency(Element shield, Element attack, boolean allowCounter) {
        String shieldId = shield.getId();
        String attackId = attack != null ? attack.getId() : "kinetic";
        Map<String, Float> map = shieldEfficiencyTable.get(shieldId);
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
        shieldBlacklist = blacklist == null ? Set.of() : Set.copyOf(new HashSet<>(blacklist));
        Map<Element, Integer> next = new HashMap<>();
        if (weights != null) {
            next.putAll(weights);
        }
        // 兜底：未配置的元素取其定义中的默认护盾权重（护盾池不硬排除任何元素类型）
        for (Element type : ElementRegistry.allElements()) {
            next.putIfAbsent(type, defaultShieldWeight(type));
        }
        shieldWeights = Map.copyOf(next);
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
        if (entityId == null || shieldBlacklist.contains(entityId)) {
            return;
        }
        Set<String> next = new HashSet<>(shieldBlacklist);
        next.add(entityId);
        shieldBlacklist = Set.copyOf(next);
    }

    public static void removeShieldBlacklist(String entityId) {
        if (entityId == null || !shieldBlacklist.contains(entityId)) {
            return;
        }
        Set<String> next = new HashSet<>(shieldBlacklist);
        next.remove(entityId);
        shieldBlacklist = Set.copyOf(next);
    }

    public static boolean isShieldBlacklisted(String entityId) {
        return shieldBlacklist.contains(entityId);
    }

    public static boolean isShieldBlacklisted(LivingEntity entity) {
        ResourceLocation key = ForgeRegistries.ENTITY_TYPES.getKey(entity.getType());
        return key != null && shieldBlacklist.contains(key.toString());
    }

    public static void setShieldWeight(Element element, int weight) {
        if (element == null) {
            return;
        }
        Map<Element, Integer> next = new HashMap<>(shieldWeights);
        next.put(element, Math.max(0, weight));
        shieldWeights = Map.copyOf(next);
    }

    public static Map<Element, Integer> getShieldWeights() {
        return new HashMap<>(shieldWeights);
    }

    public static Element rollShieldElement(net.minecraft.util.RandomSource random) {
        return ElementWeightHelper.weightedRoll(random, shieldWeights);
    }

    /** 新动态元素注册后刷新护盾默认权重（JSON/API 新建元素调用） */
    public static void refreshDynamicElementPools() {
        Map<Element, Integer> next = new HashMap<>(shieldWeights);
        for (Element type : ElementRegistry.allElements()) {
            next.putIfAbsent(type, defaultShieldWeight(type));
        }
        shieldWeights = Map.copyOf(next);
    }

    public static Element rollShieldElement(net.minecraft.util.RandomSource random, Element boosted) {
        if (boosted == null) {
            return rollShieldElement(random);
        }
        Map<Element, Integer> weights = new HashMap<>(shieldWeights);
        Integer weight = weights.get(boosted);
        if (weight != null && weight > 0) {
            weights.put(boosted, weight * 2);
        }
        return ElementWeightHelper.weightedRoll(random, weights);
    }
}
