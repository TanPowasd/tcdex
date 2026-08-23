package org.tp.tcdex.element;

import net.minecraft.util.RandomSource;

import java.util.ArrayList;
import java.util.List;
import java.util.Map;

/**
 * 元素加权随机工具。
 */
public final class ElementWeightHelper {

    private ElementWeightHelper() {
    }

    /** 按权重随机；权重全 0 时退化为等概率（排除无法通过元素充能获得的元素：月/水/棱镜，见 {@link ElementManager#canBeCharged}） */
    public static Element weightedRoll(RandomSource random, Map<Element, Integer> weights) {
        int total = 0;
        for (Integer weight : weights.values()) {
            total += weight;
        }
        if (total <= 0) {
            List<Element> candidates = new ArrayList<>();
            for (Element type : ElementRegistry.allElements()) {
                if (ElementManager.canBeCharged(type)) {
                    candidates.add(type);
                }
            }
            return candidates.get(random.nextInt(candidates.size()));
        }
        int roll = random.nextInt(total);
        for (Map.Entry<Element, Integer> entry : weights.entrySet()) {
            roll -= entry.getValue();
            if (roll < 0) {
                return entry.getKey();
            }
        }
        return ElementRegistry.allElements().iterator().next();
    }
}
