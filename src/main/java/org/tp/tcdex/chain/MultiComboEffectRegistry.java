package org.tp.tcdex.chain;

import org.tp.tcdex.element.Element;
import org.tp.tcdex.reaction.ReactionType;

import java.util.ArrayList;
import java.util.Collection;
import java.util.Comparator;
import java.util.HashMap;
import java.util.List;
import java.util.Map;
import org.tp.tcdex.element.Elements;

/**
 * 多元素链组合（三元及以上）专属效果注册表。
 *
 * <p>用于丰富元素链的多元素组合类型：不仅只有二元专属效果，
 * 三元、四元等组合也可以拥有独立名称与强化效果。</p>
 */
public final class MultiComboEffectRegistry {

    private static final Map<String, MultiComboEffect> EFFECTS = new HashMap<>();

    static {
        // ===== 三元组合 =====
        add(List.of(Elements.SOLAR, Elements.TIDE, Elements.STASIS),
                "霜炎爆", "Frostflare", ReactionType.DAMAGE, 16f, 0, 3f, 1f);
        add(List.of(Elements.ARC, Elements.TIDE, Elements.STASIS),
                "雷暴冻结", "Stormfreeze", ReactionType.CONTROL, 0f, 100, 3f, 1f);
        add(List.of(Elements.VOID, Elements.MISTFLOW, Elements.SINKSTAR),
                "虚空星爆", "Void Starburst", ReactionType.DAMAGE, 18f, 0, 3.5f, 1f);
        add(List.of(Elements.MOON, Elements.VOID, Elements.SINKSTAR),
                "月结晶", "Moon Crystal", ReactionType.SHIELD, 0f, 240, 0f, 3f);
        add(List.of(Elements.MOON, Elements.ARC, Elements.TIDE),
                "月感电", "Moonvolt", ReactionType.DAMAGE, 16f, 0, 2.5f, 1f);
        add(List.of(Elements.PRISM, Elements.SOLAR, Elements.VOID),
                "棱镜湮灭", "Prismatic Annihilation", ReactionType.DAMAGE, 20f, 0, 3f, 1f);
        add(List.of(Elements.PRISM, Elements.ARC, Elements.STASIS),
                "棱镜霜雷", "Prismatic Frostvolt", ReactionType.CONTROL, 0f, 120, 3f, 1f);
        add(List.of(Elements.SOLAR, Elements.STASIS, Elements.STRAND),
                "灰烬束缚", "Ashbind", ReactionType.DAMAGE, 14f, 0, 2.5f, 1f);
        add(List.of(Elements.ARC, Elements.VOID, Elements.MOON),
                "三相暗雷", "Trinity Darkvolt", ReactionType.DAMAGE, 18f, 0, 3f, 1f);
        add(List.of(Elements.SOLAR, Elements.ARC, Elements.MISTFLOW),
                "日雷风爆", "Solstorm", ReactionType.DIFFUSION, 0f, 0, 4f, 1f);

        // ===== 四元组合 =====
        add(List.of(Elements.SOLAR, Elements.ARC, Elements.VOID, Elements.TIDE),
                "元素大融合", "Elemental Fusion", ReactionType.DAMAGE, 26f, 0, 3.5f, 1f);
        add(List.of(Elements.MOON, Elements.VOID, Elements.STRAND, Elements.SINKSTAR),
                "月蚀星缚", "Eclipsestar Bind", ReactionType.SHIELD, 0f, 280, 0f, 3f);
        add(List.of(Elements.PRISM, Elements.SOLAR, Elements.ARC, Elements.STASIS),
                "棱镜烈冰风暴", "Prismatic Froststorm", ReactionType.CONTROL, 0f, 140, 4f, 1f);
        add(List.of(Elements.SOLAR, Elements.ARC, Elements.VOID, Elements.MOON),
                "四相原力", "Quad Primal", ReactionType.DAMAGE, 28f, 0, 4f, 1f);
    }

    private MultiComboEffectRegistry() {
    }

    private static void add(List<Element> elements, String cn, String en,
                            ReactionType type, float damage, int duration, float radius, float intensity) {
        List<Element> copy = new ArrayList<>(elements);
        copy.sort(Comparator.comparing(Element::getId));
        MultiComboEffect effect = new MultiComboEffect(List.copyOf(copy), cn, en, type, damage, duration, radius, intensity);
        EFFECTS.put(key(copy), effect);
    }

    private static String key(List<Element> elements) {
        StringBuilder sb = new StringBuilder();
        for (Element element : elements) {
            if (sb.length() > 0) {
                sb.append('_');
            }
            sb.append(element.getId());
        }
        return sb.toString();
    }

    /** 查找链中所有已覆盖的多元素组合效果（按元素数量降序 → 伤害降序 → id 字典序，确定性） */
    public static List<MultiComboEffect> findFor(Collection<Element> available) {
        List<MultiComboEffect> result = new ArrayList<>();
        for (MultiComboEffect effect : EFFECTS.values()) {
            if (available.containsAll(effect.elements())) {
                result.add(effect);
            }
        }
        // 旧实现返回 HashMap 迭代序（哈希桶偶然序），调用方只取前 N 条，
        // 导致「同一条链触发哪个组合」无法预测。改为显式排序：元素越多越优先，
        // 同元素数时伤害越高越优先，再按 id 字典序保证稳定。
        // 注意：reversed() 必须分别作用于单个比较器，作用于整链会把前面的
        // 排序也反转（曾导致元素数升序优先，见逻辑检查）。
        result.sort(Comparator
                .comparingInt((MultiComboEffect e) -> e.elements().size()).reversed()
                .thenComparing(Comparator.comparing(MultiComboEffect::damage).reversed())
                .thenComparing(e -> key(e.elements())));
        return result;
    }

    public static Collection<MultiComboEffect> getAll() {
        return EFFECTS.values();
    }
}
