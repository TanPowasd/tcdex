package org.tp.tcdex.api;

import net.minecraft.resources.ResourceKey;
import net.minecraft.world.damagesource.DamageType;
import net.minecraft.world.entity.LivingEntity;
import org.tp.tcdex.element.ElementDefinition;
import org.tp.tcdex.element.CustomElement;
import org.tp.tcdex.damage.ElementDamageTypeRegistry;
import org.tp.tcdex.element.Element;
import org.tp.tcdex.element.ElementBehavior;
import org.tp.tcdex.element.ElementBehaviorRegistry;
import org.tp.tcdex.element.ElementBreakEffect;
import org.tp.tcdex.element.ElementBreakEffectRegistry;
import org.tp.tcdex.element.ElementBurstEffect;
import org.tp.tcdex.element.ElementBurstRegistry;
import org.tp.tcdex.element.ElementEffectProcessor;
import org.tp.tcdex.element.ElementKeywordHandler;
import org.tp.tcdex.element.ElementEffectRegistry;
import org.tp.tcdex.element.ElementKeywordRegistry;
import org.tp.tcdex.element.ElementManager;
import org.tp.tcdex.element.ElementCategory;
import org.tp.tcdex.element.ElementRegistry;
import org.tp.tcdex.element.ElementShieldManager;
import org.tp.tcdex.modifier.elemental.IElementalEntity;
import java.util.Map;

/**
 * TCDEX 元素系统对外 API。
 *
 * <p>附属 mod 可通过此类：注册自定义护盾提供器、维护护盾黑名单、调整元素盾生成权重、
 * 查询元素抗性/实体元素数据、获取元素攻击 hook 用于词条联动。</p>
 */
public final class TcdexElementAPI {

    private TcdexElementAPI() {
    }

    // ===== 元素定义注册（数据驱动扩展） =====

    /** 注册自定义元素定义 */
    public static void registerElement(ElementDefinition definition) {
        ElementRegistry.register(definition);
        ElementManager.refreshDynamicElementPools();
        ElementShieldManager.refreshDynamicElementPools();
    }

    /** 注册自定义元素效果处理器 */
    public static void registerElementEffect(Element type, ElementEffectProcessor processor) {
        ElementEffectRegistry.register(type, processor);
    }

    /** 注册自定义元素行为包（战斗/tick/击杀/环境扩展） */
    public static void registerElementBehavior(Element type, ElementBehavior behavior) {
        ElementBehaviorRegistry.register(type, behavior);
    }

    /** 注册一个动态元素身份 */
    public static void registerElementIdentity(Element element) {
        ElementRegistry.register(element);
    }

    /** 为元素注册/覆盖伤害类型 */
    public static void registerElementDamageType(Element element, ResourceKey<DamageType> damageType) {
        ElementDamageTypeRegistry.register(element, damageType);
    }

    /** 注册元素关键词处理器（Shatter/Weaken/Sever/Volatile/Jolt/Refract 等扩展） */
    public static void registerElementKeywordHandler(Element element, ElementKeywordHandler handler) {
        ElementKeywordRegistry.register(element, handler);
    }

    /** 注册/覆盖破绽类型效果 */
    public static void registerElementBreakEffect(Element element, ElementBreakEffect effect) {
        ElementBreakEffectRegistry.register(element, effect);
    }

    /** 注册/覆盖元素爆发效果 */
    public static void registerElementBurst(Element element, ElementBurstEffect effect) {
        ElementBurstRegistry.register(element, effect);
    }

    /** 按 id 获取动态元素身份 */
    public static Element getElement(String id) {
        return ElementRegistry.getElement(id);
    }

    /**
     * 创建并注册一个全新的动态元素身份（已存在则直接返回）。
     *
     * @param id       唯一字符串 id，如 "mymod:fire"
     * @param category 元素分类
     * @return 注册后的动态元素身份
     */
    public static Element registerNewElement(String id, ElementCategory category) {
        Element existing = ElementRegistry.getElement(id);
        if (existing != null) {
            return existing;
        }
        Element element = new Element(id, category);
        ElementRegistry.register(element);
        return element;
    }

    /** 注册完整自定义元素（定义 + 行为 + 处理器一次注册） */
    public static void registerCustomElement(CustomElement customElement) {
        if (customElement == null) {
            return;
        }
        ElementRegistry.register(customElement.toDefinition());
        if (customElement.getBehavior() != null) {
            ElementBehaviorRegistry.register(customElement.getType(), customElement.getBehavior());
        }
        if (customElement.getProcessor() != null) {
            ElementEffectRegistry.register(customElement.getType(), customElement.getProcessor());
        }
        if (customElement.getKeywordHandler() != null) {
            ElementKeywordRegistry.register(customElement.getType(), customElement.getKeywordHandler());
        }
        if (customElement.getBreakEffect() != null) {
            ElementBreakEffectRegistry.register(customElement.getType(), customElement.getBreakEffect());
        }
        if (customElement.getBurstEffect() != null) {
            ElementBurstRegistry.register(customElement.getType(), customElement.getBurstEffect());
        }
        if (customElement.getDamageType() != null) {
            ElementDamageTypeRegistry.register(customElement.getType(), customElement.getDamageType());
        }
        ElementManager.refreshDynamicElementPools();
        ElementShieldManager.refreshDynamicElementPools();
    }

    // ===== 护盾提供器 =====

    /** 注册自定义护盾提供器（分配优先级高于静态表/随机，低于黑名单） */
    public static void registerShieldProvider(IElementShieldProvider provider) {
        ElementManager.registerShieldProvider(provider);
    }

    // ===== 护盾黑名单（绝对不带盾，兼容其他 mod 生物） =====

    /** 将某生物加入护盾黑名单（entity id，如 "minecraft:slime" 或 "othermod:boss"） */
    public static void addShieldBlacklist(String entityId) {
        ElementManager.addShieldBlacklist(entityId);
    }

    /** 将某生物移出护盾黑名单 */
    public static void removeShieldBlacklist(String entityId) {
        ElementManager.removeShieldBlacklist(entityId);
    }

    /** 查询生物是否在护盾黑名单中（entity id 匹配） */
    public static boolean isShieldBlacklisted(String entityId) {
        return ElementManager.isShieldBlacklisted(entityId);
    }

    /** 查询实体是否被判定为不带护盾（按实体注册名匹配黑名单） */
    public static boolean isShieldBlacklisted(LivingEntity entity) {
        return ElementManager.isShieldBlacklisted(entity);
    }

    // ===== 元素盾生成权重 =====

    /** 设置某元素的护盾生成权重（0 = 不生成该元素盾） */
    public static void setShieldWeight(Element element, int weight) {
        ElementManager.setShieldWeight(element, weight);
    }

    /** 获取当前护盾权重表 */
    public static Map<Element, Integer> getShieldWeights() {
        return ElementManager.getShieldWeights();
    }

    // ===== 元素充能随机权重 =====

    /**
     * 设置某元素在元素充能随机分配中的权重（0 = 不会随机到该元素）。
     * 月/水/棱镜无法通过元素充能获得，权重恒为 0（见 {@link org.tp.tcdex.element.ElementManager#canBeCharged}）。
     */
    public static void setElementWeight(Element element, int weight) {
        ElementManager.setElementWeight(element, weight);
    }

    /** 获取元素充能随机权重表 */
    public static Map<Element, Integer> getElementWeights() {
        return ElementManager.getElementWeights();
    }

    // ===== 元素怪物：怪物元素攻击（与元素护盾同源分配，独立于护盾状态） =====

    /** 获取怪物的元素攻击类型（护盾分配时固化，护盾被打破后保留；无护盾/黑名单生物返回 null = 无元素攻击） */
    @javax.annotation.Nullable
    public static Element getMonsterAttackElement(LivingEntity entity) {
        return IElementalEntity.of(entity).getAttackElement();
    }

    /** 怪物元素攻击是否开启 */
    public static boolean isMonsterAttackEnabled() {
        return ElementManager.isAttackEnabled();
    }

    /** 设置怪物元素攻击命中概率（0-1，1 = 每次命中必施加） */
    public static void setMonsterAttackChance(float chance) {
        ElementManager.setAttackChance(chance);
    }

    // ===== 元素抗性 / 弱点（Add 包注册，优先级低于配置文件） =====

    /** 注册额外元素抗性/弱点：entityId 如 "iceandfire:fire_dragon" */
    public static void registerResistance(String entityId, Element element, float multiplier) {
        ElementManager.registerResistance(entityId, element, multiplier);
    }

    // ===== 查询 =====

    /** 获取实体对某元素的伤害倍率（元素抗性/弱点） */
    public static float getResistance(LivingEntity entity, Element element) {
        return ElementManager.getResistance(entity, element);
    }

    /** 获取实体的元素状态数据（护盾/元素状态），附属 mod 可直接读写 */
    public static IElementalEntity getEntityElementData(LivingEntity entity) {
        return IElementalEntity.of(entity);
    }
}
