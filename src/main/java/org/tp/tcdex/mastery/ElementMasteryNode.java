package org.tp.tcdex.mastery;

import org.tp.tcdex.element.Element;

/**
 * 元素精通树节点。
 *
 * @param id          节点唯一 id（元素内唯一）
 * @param element     所属元素
 * @param branch      分支名：OFFENSE / CONTROL / RESOURCE
 * @param tier        层级 1~3
 * @param name        显示名
 * @param description 说明
 * @param bonusType   加成类型
 * @param value       加成数值（0.05 = +5%）
 * @param xpCost      解锁所需元素精通经验
 */
public record ElementMasteryNode(
        String id,
        Element element,
        String branch,
        int tier,
        String name,
        String description,
        MasteryBonusType bonusType,
        float value,
        float xpCost) {
}
