package org.tp.tcdex.api;

import net.minecraft.resources.ResourceKey;
import net.minecraft.world.damagesource.DamageType;
import net.minecraft.world.entity.LivingEntity;
import org.tp.tcdex.api.element.Element;
import org.tp.tcdex.api.element.ElementCategory;
import org.tp.tcdex.api.element.ElementDefinition;
import org.tp.tcdex.api.element.ElementRegistry;
import org.tp.tcdex.core.config.ConfigSnapshot;
import org.tp.tcdex.domain.damage.TcdexDamageTypes;
import org.tp.tcdex.domain.element.ElementBreakEffectRegistry;
import org.tp.tcdex.domain.element.ElementBurstRegistry;
import org.tp.tcdex.domain.element.ElementEnvironmentRegistry;
import org.tp.tcdex.domain.element.ElementKeywordRegistry;
import org.tp.tcdex.domain.element.ElementResistanceService;
import org.tp.tcdex.domain.element.ElementWeightRoller;
import org.tp.tcdex.domain.shield.MonsterShieldService;
import org.tp.tcdex.state.entity.ElementStatus;
import org.tp.tcdex.state.entity.ElementalEntityAccess;
import org.tp.tcdex.state.entity.EntityElementalComponent;

import javax.annotation.Nullable;
import java.util.Collection;
import java.util.Map;

/**
 * TCDEX 元素、怪物护盾、抗性与实体元素状态统一对外 API 门面。
 */
public final class TcdexElementsApi {

    private TcdexElementsApi() {
    }

    // ===== 元素注册与查询 =====

    public static void registerElement(ElementDefinition definition) {
        ElementRegistry.register(definition);
    }

    public static void registerElementIdentity(Element element) {
        ElementRegistry.registerIdentity(element);
    }

    public static Element registerNewElement(String id, ElementCategory category) {
        return ElementRegistry.registerNew(id, category);
    }

    @Nullable
    public static Element getElement(String id) {
        return ElementRegistry.getElement(id);
    }

    @Nullable
    public static ElementDefinition getDefinition(Element element) {
        return ElementRegistry.get(element);
    }

    public static Collection<ElementDefinition> allDefinitions() {
        return ElementRegistry.allDefinitions();
    }

    // ===== 元素行为与伤害类型扩展 =====

    public static void registerElementDamageType(Element element, ResourceKey<DamageType> damageType) {
        TcdexDamageTypes.registerElementDamageType(element, damageType);
    }

    public static void registerKeywordHandler(Element element, ElementKeywordRegistry.KeywordHandler handler) {
        ElementKeywordRegistry.register(element, handler);
    }

    public static void registerBreakEffect(Element element, ElementBreakEffectRegistry.BreakEffect effect) {
        ElementBreakEffectRegistry.register(element, effect);
    }

    public static void registerBurstEffect(Element element, ElementBurstRegistry.BurstEffect effect) {
        ElementBurstRegistry.register(element, effect);
    }

    public static void registerEnvironmentHandler(Element element, ElementEnvironmentRegistry.EnvironmentHandler handler) {
        ElementEnvironmentRegistry.register(element, handler);
    }

    // ===== 护盾提供器、黑名单与生成权重 =====

    public static void registerShieldProvider(MonsterShieldService.ShieldProvider provider) {
        MonsterShieldService.registerShieldProvider(provider);
    }

    public static void addShieldBlacklist(String entityId) {
        MonsterShieldService.addBlacklistOverride(entityId);
    }

    public static void removeShieldBlacklist(String entityId) {
        MonsterShieldService.removeBlacklistOverride(entityId);
    }

    public static boolean isShieldBlacklisted(String entityId) {
        return MonsterShieldService.isBlacklisted(entityId);
    }

    public static boolean isShieldBlacklisted(LivingEntity entity) {
        return MonsterShieldService.isBlacklisted(entity);
    }

    public static void setShieldWeight(Element element, int weight) {
        ElementWeightRoller.setShieldWeightOverride(element, weight);
    }

    public static Map<Element, Integer> getShieldWeights() {
        return ElementWeightRoller.effectiveShieldWeights();
    }

    public static void setChargeWeight(Element element, int weight) {
        ElementWeightRoller.setChargeWeightOverride(element, weight);
    }

    public static Map<Element, Integer> getChargeWeights() {
        return ElementWeightRoller.effectiveChargeWeights();
    }

    // ===== 怪物元素攻击与抗性 =====

    @Nullable
    public static Element getMonsterAttackElement(LivingEntity entity) {
        return ElementalEntityAccess.of(entity).attackElement();
    }

    public static boolean isMonsterAttackEnabled() {
        return ConfigSnapshot.get().elements().monsterAttacksEnabled();
    }

    public static void registerResistance(String entityId, Element element, float multiplier) {
        ElementResistanceService.registerResistance(entityId, element, multiplier);
    }

    public static float getResistance(LivingEntity entity, Element element) {
        return ElementResistanceService.getResistance(entity, element);
    }

    // ===== 实体元素状态与护盾读写 =====

    public static EntityElementalComponent getEntityComponent(LivingEntity entity) {
        return ElementalEntityAccess.of(entity);
    }

    public static Map<Element, ElementStatus> getActiveStatuses(LivingEntity entity) {
        return ElementalEntityAccess.of(entity).statesView();
    }

    @Nullable
    public static Element getShieldElement(LivingEntity entity) {
        return ElementalEntityAccess.of(entity).shieldElement();
    }

    public static float getShieldAmount(LivingEntity entity) {
        return ElementalEntityAccess.of(entity).shieldAmount();
    }

    public static void setMonsterShield(LivingEntity entity, Element element, float amount) {
        ElementalEntityAccess.of(entity).setShield(element, amount);
    }
}
