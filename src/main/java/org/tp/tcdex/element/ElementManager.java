package org.tp.tcdex.element;

import net.minecraft.resources.ResourceLocation;
import net.minecraft.world.entity.LivingEntity;
import net.minecraftforge.registries.ForgeRegistries;
import org.tp.tcdex.api.IElementShieldProvider;

import java.util.HashMap;
import java.util.List;
import java.util.Map;

/**
 * 元素系统统一门面（Facade）。
 *
 * <p>重构后内部按职责拆分为：</p>
 * <ul>
 *   <li>{@link ElementResistanceManager}：元素抗性 / 弱点</li>
 *   <li>{@link ElementShieldManager}：元素护盾、破盾效率、护盾分配</li>
 *   <li>{@link ElementMonsterAttackManager}：怪物元素攻击</li>
 *   <li>{@link ElementRegistry}：元素定义注册表</li>
 * </ul>
 *
 * <p>保留原有静态方法入口，避免大范围改动调用方；后续可逐步迁移到直接使用各 Manager。</p>
 */
public final class ElementManager {

    /**
     * 元素充能随机权重（运行时权重表；资格来自注册表定义的 chargeable 标志，
     * 权重可经 config 的 elementWeight* 调整）。
     *
     * <p><b>不可变快照 + volatile 换入</b>：{@link #reloadElementWeights} 由
     * {@code Config.onLoad} 调用（可能来自 Forge 配置监视线程），而
     * {@link #rollElement} 在游戏线程迭代该表。旧实现直接 {@code clear()} + {@code putAll}
     * 改一张共享 HashMap——重载与随机撞车时 {@code weightedRoll} 迭代 entrySet 抛
     * {@code ConcurrentModificationException}，或看到清空后的半张表（权重全 0 → 退化为等概率）。</p>
     */
    private static volatile Map<Element, Integer> elementWeights = buildDefaultWeights();

    private static Map<Element, Integer> buildDefaultWeights() {
        Map<Element, Integer> weights = new HashMap<>();
        for (Element type : ElementRegistry.allElements()) {
            weights.put(type, canBeCharged(type) ? 1 : 0);
        }
        return Map.copyOf(weights);
    }

    /**
     * 该元素是否可以通过元素充能获得。
     * <b>重构后</b>：读 {@link ElementRegistry} 定义中的 {@code chargeable} 标志——
     * 月/水/棱镜/动能在定义中声明为 false；附属通过自定义元素定义同样参与本判定。
     */
    public static boolean canBeCharged(Element type) {
        if (type == null) {
            return false;
        }
        ElementDefinition definition = ElementRegistry.get(type);
        return definition != null && definition.isChargeable();
    }

    /** 元素附着量自然衰减速度（每 tick 减少量；默认 0.01）——配置线程写、游戏线程读 */
    private static volatile float auraDecayPerTick = 0.01f;

    private ElementManager() {
    }

    // ===== 元素克制（数据来自注册表定义的 counter 字段） =====

    /**
     * 获取克制该元素的元素。
     * <b>重构后</b>：环形克制链（烈日→电能→虚空→冰影→缚丝→落星→罡流→烈日）
     * 由各元素定义的 {@code counter} 字段表达；月/水/棱镜/动能无克制位（返回 null）。
     */
    @javax.annotation.Nullable
    public static Element getCounterElement(Element element) {
        ElementDefinition definition = ElementRegistry.get(element);
        return definition == null ? null : definition.getCounterElement();
    }

    public static boolean isCounterElement(Element shield, Element attack) {
        Element counter = getCounterElement(shield);
        return counter != null && counter.equals(attack);
    }

    // ===== 附着衰减 =====

    public static float getAuraDecayPerTick() {
        return auraDecayPerTick;
    }

    public static void setAuraDecayPerTick(float decay) {
        auraDecayPerTick = Math.max(0.0f, decay);
    }

    // ===== 元素 ID 解析 =====

    /**
     * 按 id 解析元素身份；未注册返回 null。
     *
     * <p>直接查注册表哈希表（O(1)）。旧实现遍历 {@code allElements()}——而后者每次调用
     * 都<b>新建一个 ArrayList 拷贝</b>整张注册表；该方法处在每个网络包解码、
     * 每次 NBT 读取、每帧 HUD 渲染的热路径上。</p>
     */
    @javax.annotation.Nullable
    public static Element parseElement(String id) {
        return id == null || id.isEmpty() ? null : ElementRegistry.getElement(id);
    }

    // ===== 元素抗性 / 弱点 =====

    public static void reloadResistances(List<? extends String> entries) {
        ElementResistanceManager.reload(entries);
    }

    public static void registerResistance(String entityId, Element element, float multiplier) {
        ElementResistanceManager.registerResistance(entityId, element, multiplier);
    }

    public static float getResistance(LivingEntity entity, Element element) {
        return ElementResistanceManager.getResistance(entity, element);
    }

    // ===== 元素护盾 =====

    public static void reloadShieldEfficiencyTable(List<? extends String> entries) {
        ElementShieldManager.reloadShieldEfficiencyTable(entries);
    }

    public static float getShieldEfficiency(Element shield, Element attack) {
        return ElementShieldManager.getShieldEfficiency(shield, attack);
    }

    public static void reloadShieldConfig(List<? extends String> blacklist, Map<Element, Integer> weights) {
        ElementShieldManager.reloadShieldConfig(blacklist, weights);
    }

    public static void registerShieldProvider(IElementShieldProvider provider) {
        ElementShieldManager.registerShieldProvider(provider);
    }

    public static Element getProviderShieldElement(LivingEntity entity) {
        return ElementShieldManager.getProviderShieldElement(entity);
    }

    public static void addShieldBlacklist(String entityId) {
        ElementShieldManager.addShieldBlacklist(entityId);
    }

    public static void removeShieldBlacklist(String entityId) {
        ElementShieldManager.removeShieldBlacklist(entityId);
    }

    public static boolean isShieldBlacklisted(String entityId) {
        return ElementShieldManager.isShieldBlacklisted(entityId);
    }

    public static boolean isShieldBlacklisted(LivingEntity entity) {
        return ElementShieldManager.isShieldBlacklisted(entity);
    }

    public static void setShieldWeight(Element element, int weight) {
        ElementShieldManager.setShieldWeight(element, weight);
    }

    public static Map<Element, Integer> getShieldWeights() {
        return ElementShieldManager.getShieldWeights();
    }

    public static Element rollShieldElement(net.minecraft.util.RandomSource random) {
        return ElementShieldManager.rollShieldElement(random);
    }

    public static Element rollShieldElement(net.minecraft.util.RandomSource random, Element boosted) {
        return ElementShieldManager.rollShieldElement(random, boosted);
    }

    // ===== 怪物元素攻击 =====

    public static boolean isAttackEnabled() {
        return ElementMonsterAttackManager.isAttackEnabled();
    }

    public static float getAttackChance() {
        return ElementMonsterAttackManager.getAttackChance();
    }

    public static void setAttackChance(float chance) {
        ElementMonsterAttackManager.setAttackChance(chance);
    }

    public static void reloadAttackConfig(boolean enabled, double chance) {
        ElementMonsterAttackManager.reloadAttackConfig(enabled, chance);
    }

    // ===== 元素充能随机权重 =====

    public static void reloadElementWeights(Map<Element, Integer> weights) {
        Map<Element, Integer> next = new HashMap<>();
        if (weights != null) {
            next.putAll(weights);
        }
        for (Element type : ElementRegistry.allElements()) {
            if (!canBeCharged(type)) {
                next.put(type, 0); // 硬排除：即使配置/API 传入也强制为 0
            } else {
                next.putIfAbsent(type, 1);
            }
        }
        elementWeights = Map.copyOf(next);
    }

    public static void setElementWeight(Element element, int weight) {
        if (element == null) {
            return;
        }
        Map<Element, Integer> next = new HashMap<>(elementWeights);
        // 月/水/棱镜不可通过充能获得：权重恒为 0
        next.put(element, canBeCharged(element) ? Math.max(0, weight) : 0);
        elementWeights = Map.copyOf(next);
    }

    public static Map<Element, Integer> getElementWeights() {
        return new HashMap<>(elementWeights);
    }

    public static Element rollElement(net.minecraft.util.RandomSource random) {
        return ElementWeightHelper.weightedRoll(random, elementWeights);
    }

    /** 新动态元素注册后刷新运行时不重复权重表（JSON/API 新建元素调用） */
    public static void refreshDynamicElementPools() {
        Map<Element, Integer> next = new HashMap<>(elementWeights);
        for (Element type : ElementRegistry.allElements()) {
            if (!canBeCharged(type)) {
                next.put(type, 0);
            } else {
                next.putIfAbsent(type, 1);
            }
        }
        elementWeights = Map.copyOf(next);
    }

    // ===== 通用 =====

    public static boolean isMonster(LivingEntity entity) {
        return entity instanceof net.minecraft.world.entity.monster.Enemy
                || entity.getType().getCategory() == net.minecraft.world.entity.MobCategory.MONSTER;
    }
}
