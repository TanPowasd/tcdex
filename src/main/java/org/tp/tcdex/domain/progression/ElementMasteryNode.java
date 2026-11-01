package org.tp.tcdex.domain.progression;

import org.tp.tcdex.api.element.Element;

import javax.annotation.Nullable;

/**
 * 元素精通树单个节点定义。
 */
public record ElementMasteryNode(
        String id,
        @Nullable Element element,
        String branch,
        int tier,
        String name,
        String description,
        MasteryBonusType bonusType,
        float value,
        float xpCost
) {}
