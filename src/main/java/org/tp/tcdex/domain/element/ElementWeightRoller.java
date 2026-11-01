package org.tp.tcdex.domain.element;

import net.minecraft.util.RandomSource;
import org.tp.tcdex.api.element.Element;
import org.tp.tcdex.api.element.ElementDefinition;
import org.tp.tcdex.api.element.ElementRegistry;
import org.tp.tcdex.core.config.ConfigSnapshot;

import javax.annotation.Nullable;
import java.util.HashMap;
import java.util.Map;
import java.util.concurrent.ConcurrentHashMap;

/**
 * 充能元素与护盾元素的加权随机抽取器（融合 {@link ConfigSnapshot} 配置、动态元素默认值与 API 运行时覆盖）。
 */
public final class ElementWeightRoller {

    private static final Map<Element, Integer> CHARGE_OVERRIDES = new ConcurrentHashMap<>();
    private static final Map<Element, Integer> SHIELD_OVERRIDES = new ConcurrentHashMap<>();

    private ElementWeightRoller() {
    }

    public static void setChargeWeightOverride(Element element, int weight) {
        if (element != null) {
            CHARGE_OVERRIDES.put(element, Math.max(0, weight));
        }
    }

    public static void setShieldWeightOverride(Element element, int weight) {
        if (element != null) {
            SHIELD_OVERRIDES.put(element, Math.max(0, weight));
        }
    }

    public static Map<Element, Integer> effectiveChargeWeights() {
        Map<Element, Integer> weights = new HashMap<>(ConfigSnapshot.get().elements().chargeWeights());
        for (ElementDefinition def : ElementRegistry.allDefinitions()) {
            if (def.chargeable() && !def.pseudo()) {
                weights.putIfAbsent(def.element(), 1);
            }
        }
        weights.putAll(CHARGE_OVERRIDES);
        return weights;
    }

    public static Map<Element, Integer> effectiveShieldWeights() {
        Map<Element, Integer> weights = new HashMap<>(ConfigSnapshot.get().shields().shieldWeights());
        for (ElementDefinition def : ElementRegistry.allDefinitions()) {
            weights.putIfAbsent(def.element(), def.shieldWeight());
        }
        weights.putAll(SHIELD_OVERRIDES);
        return weights;
    }

    @Nullable
    public static Element rollChargeElement(RandomSource random) {
        return weightedRoll(random, effectiveChargeWeights());
    }

    @Nullable
    public static Element rollShieldElement(RandomSource random, @Nullable Element boostedDominant) {
        Map<Element, Integer> weights = effectiveShieldWeights();
        if (boostedDominant != null) {
            Integer current = weights.get(boostedDominant);
            if (current != null && current > 0) {
                weights = new HashMap<>(weights);
                weights.put(boostedDominant, current * 2);
            }
        }
        return weightedRoll(random, weights);
    }

    @Nullable
    public static Element weightedRoll(RandomSource random, Map<Element, Integer> weights) {
        if (weights == null || weights.isEmpty()) {
            return null;
        }
        int total = 0;
        for (Integer w : weights.values()) {
            if (w != null && w > 0) {
                total += w;
            }
        }
        if (total <= 0) {
            return null;
        }
        int roll = random.nextInt(total);
        int cursor = 0;
        for (Map.Entry<Element, Integer> entry : weights.entrySet()) {
            int w = entry.getValue() == null ? 0 : entry.getValue();
            if (w <= 0) {
                continue;
            }
            cursor += w;
            if (roll < cursor) {
                return entry.getKey();
            }
        }
        return null;
    }
}
