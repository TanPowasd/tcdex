package org.tp.tcdex.mastery;

import org.tp.tcdex.element.Element;
import org.tp.tcdex.element.Elements;

import java.util.ArrayList;
import java.util.Collections;
import java.util.HashMap;
import java.util.List;
import java.util.Map;

/**
 * 元素精通树注册表。
 *
 * <p>内置元素使用统一生成的默认树；附属 Mod / JSON 可为指定元素注册自定义节点。
 * 动态元素未注册时回退到默认通用树。</p>
 */
public final class ElementMasteryTreeRegistry {

    private static final Map<Element, List<ElementMasteryNode>> TREES = new HashMap<>();
    private static final List<ElementMasteryNode> DEFAULT_TREE = createDefaultTree();

    static {
        // 内置元素默认使用同一套通用树，后续可替换为专属树
        for (Element element : List.of(
                Elements.SOLAR, Elements.ARC, Elements.VOID, Elements.STASIS, Elements.STRAND,
                Elements.MOON, Elements.MISTFLOW, Elements.TIDE, Elements.SINKSTAR,
                Elements.PRISM, Elements.KINETIC)) {
            TREES.put(element, createDefaultTreeFor(element));
        }
    }

    private ElementMasteryTreeRegistry() {
    }

    public static void registerTree(Element element, List<ElementMasteryNode> nodes) {
        if (element == null || nodes == null) {
            return;
        }
        TREES.put(element, Collections.unmodifiableList(new ArrayList<>(nodes)));
    }

    public static void registerNode(Element element, ElementMasteryNode node) {
        if (element == null || node == null) {
            return;
        }
        List<ElementMasteryNode> list = new ArrayList<>(TREES.getOrDefault(element, defaultFor(element)));
        list.removeIf(n -> n.id().equals(node.id()));
        list.add(node);
        TREES.put(element, Collections.unmodifiableList(list));
    }

    public static List<ElementMasteryNode> getTree(Element element) {
        return element == null ? DEFAULT_TREE : TREES.getOrDefault(element, defaultFor(element));
    }

    public static ElementMasteryNode getNode(Element element, String nodeId) {
        if (nodeId == null) {
            return null;
        }
        for (ElementMasteryNode node : getTree(element)) {
            if (node.id().equals(nodeId)) {
                return node;
            }
        }
        return null;
    }

    public static List<ElementMasteryNode> defaultFor(Element element) {
        if (element == null) {
            return DEFAULT_TREE;
        }
        return createDefaultTreeFor(element);
    }

    private static List<ElementMasteryNode> createDefaultTree() {
        return Collections.unmodifiableList(createDefaultTreeFor(null));
    }

    private static List<ElementMasteryNode> createDefaultTreeFor(Element element) {
        List<ElementMasteryNode> list = new ArrayList<>();
        Element target = element;
        list.add(new ElementMasteryNode("_offense_1", target, "OFFENSE", 1,
                "元素亲和", "对该元素反应伤害 +5%", MasteryBonusType.REACTION_DAMAGE, 0.05f, 30));
        list.add(new ElementMasteryNode("_control_1", target, "CONTROL", 1,
                "状态延展", "该元素状态时长 +10%", MasteryBonusType.STATUS_DURATION, 0.10f, 30));
        list.add(new ElementMasteryNode("_resource_1", target, "RESOURCE", 1,
                "充能共鸣", "该元素能量获取 +5%", MasteryBonusType.ENERGY_GAIN, 0.05f, 30));
        list.add(new ElementMasteryNode("_offense_2", target, "OFFENSE", 2,
                "反应精通", "该元素反应伤害额外 +5%", MasteryBonusType.REACTION_DAMAGE, 0.05f, 80));
        list.add(new ElementMasteryNode("_control_2", target, "CONTROL", 2,
                "控制深化", "该元素状态时长额外 +10%", MasteryBonusType.STATUS_DURATION, 0.10f, 80));
        list.add(new ElementMasteryNode("_resource_2", target, "RESOURCE", 2,
                "连携增幅", "该元素连携贡献 +5%", MasteryBonusType.CHAIN_CONTRIBUTION, 0.05f, 80));
        list.add(new ElementMasteryNode("_offense_3", target, "OFFENSE", 3,
                "爆发延展", "该元素爆发灌注时长 +10%", MasteryBonusType.BURST_DURATION, 0.10f, 160));
        list.add(new ElementMasteryNode("_control_3", target, "CONTROL", 3,
                "状态主宰", "该元素状态时长额外 +10%", MasteryBonusType.STATUS_DURATION, 0.10f, 160));
        list.add(new ElementMasteryNode("_resource_3", target, "RESOURCE", 3,
                "破盾专家", "该元素护盾破盾效率 +5%", MasteryBonusType.SHIELD_EFFICIENCY, 0.05f, 160));
        return list;
    }
}
