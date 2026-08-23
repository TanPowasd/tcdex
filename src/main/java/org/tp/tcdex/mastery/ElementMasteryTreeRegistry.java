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
        // 内置元素使用专属精通树
        for (Element element : List.of(
                Elements.SOLAR, Elements.ARC, Elements.VOID, Elements.STASIS, Elements.STRAND,
                Elements.MOON, Elements.MISTFLOW, Elements.TIDE, Elements.SINKSTAR,
                Elements.PRISM, Elements.KINETIC)) {
            TREES.put(element, createDedicatedTree(element));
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

    private static final Map<String, String[]> DEDICATED_NAMES = Map.ofEntries(
            Map.entry("solar", new String[]{"烈日灼心", "燃爆", "日冕", "灼烧延展", "焦痕", "燎原", "暖流", "余火", "日辉"}),
            Map.entry("arc", new String[]{"电光", "过载", "雷暴", "感电", "连锁", "增幅", "蓄能", "弧光", "雷霆"}),
            Map.entry("void", new String[]{"侵蚀", "湮灭", "虚空", "虚弱", "枯萎", "吞噬", "暗涌", "裂解", "深渊"}),
            Map.entry("stasis", new String[]{"冻寒", "碎冰", "极寒", "霜封", "冰裂", "凝滞", "静谧", "冰心", "霜环"}),
            Map.entry("strand", new String[]{"缠绕", "绞索", "织网", "束缚", "悬挂", "绞杀", "藤蔓", "韧性", "织甲"}),
            Map.entry("moon", new String[]{"月华", "暗月", "月蚀", "月影", "沉眠", "月潮", "月光", "月辉", "月陨"}),
            Map.entry("mistflow", new String[]{"清风", "疾风", "风暴", "岚流", "气旋", "卷云", "风息", "疾行", "天风"}),
            Map.entry("tide", new String[]{"潮声", "深流", "洪涛", "潮湿", "漩涡", "润泽", "水汽", "鲸波", "沧海"}),
            Map.entry("sinkstar", new String[]{"星核", "引力", "坍缩", "重压", "星坠", "牵引", "星尘", "星辉", "流星"}),
            Map.entry("prism", new String[]{"棱光", "折射", "分光", "万色", "镜反", "棱镜", "光谱", "虹彩", "全色"}),
            Map.entry("kinetic", new String[]{"动能", "冲击", "破甲", "震荡", "贯穿", "崩坏", "劲力", "钝击", "霸体"})
    );

    private static List<ElementMasteryNode> createDedicatedTree(Element element) {
        String[] names = DEDICATED_NAMES.getOrDefault(element.getId(), new String[]{
                "元素亲和", "状态延展", "充能共鸣", "反应精通", "控制深化", "连携增幅", "爆发延展", "状态主宰", "破盾专家"});
        float[] values = new float[]{0.05f, 0.10f, 0.05f, 0.05f, 0.10f, 0.05f, 0.10f, 0.10f, 0.05f};
        float[] costs = new float[]{30, 30, 30, 80, 80, 80, 160, 160, 160};
        String[] branches = new String[]{"OFFENSE", "CONTROL", "RESOURCE", "OFFENSE", "CONTROL", "RESOURCE", "OFFENSE", "CONTROL", "RESOURCE"};
        int[] tiers = new int[]{1, 1, 1, 2, 2, 2, 3, 3, 3};
        MasteryBonusType[] types = new MasteryBonusType[]{
                MasteryBonusType.REACTION_DAMAGE, MasteryBonusType.STATUS_DURATION, MasteryBonusType.ENERGY_GAIN,
                MasteryBonusType.REACTION_DAMAGE, MasteryBonusType.STATUS_DURATION, MasteryBonusType.CHAIN_CONTRIBUTION,
                MasteryBonusType.BURST_DURATION, MasteryBonusType.STATUS_DURATION, MasteryBonusType.SHIELD_EFFICIENCY
        };
        List<ElementMasteryNode> list = new ArrayList<>();
        for (int i = 0; i < names.length; i++) {
            list.add(new ElementMasteryNode(
                    element.getId() + "_" + branches[i].toLowerCase() + "_" + tiers[i],
                    element, branches[i], tiers[i], names[i],
                    "元素精通：" + names[i],
                    types[i], values[i], costs[i]));
        }
        return list;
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
