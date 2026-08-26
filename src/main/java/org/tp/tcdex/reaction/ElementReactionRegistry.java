package org.tp.tcdex.reaction;

import org.tp.tcdex.element.Element;

import java.util.ArrayList;
import java.util.Collection;
import java.util.List;
import java.util.Map;
import java.util.HashMap;
import org.tp.tcdex.element.Elements;

/**
 * TCDEX 元素反应注册中心。
 *
 * <p>支持二元反应（自动注册反向）与带催化剂的三元反应（只注册指定方向）。
 * 查询以「附着元素 → 触发元素」为键。</p>
 *
 * <p><b>同一 (aura, trigger) 键可容纳多条候选</b>：三元反应与二元回落可以共存
 * （如 月+虚空+落星 月结晶 与 月+虚空 月蚀侵蚀）。{@link #find} 返回最优候选：
 * 催化剂齐备的三元反应优先，否则取优先级最高的回落；{@link #findAll} 返回全部候选，
 * 供引擎在「催化剂不足但存在多条可触发候选」时按优先级竞争。</p>
 *
 * <p><b>覆盖度</b>：10 个参与反应的元素共 45 个无序组合全部有定义；
 * 加上反向自动注册与月系二元回落，任意触发顺序都能找到反应。</p>
 */
public final class ElementReactionRegistry {

    /** 附着元素 → （触发元素 → 该方向全部候选反应，按注册序） */
    private static final Map<Element, Map<Element, List<ElementReaction>>> REACTIONS = new HashMap<>();

    static {
        registerDefaultReactions();
    }

    private ElementReactionRegistry() {
    }

    /**
     * 注册一条反应；二元反应自动注册反向，三元反应（带催化剂）与 {@code oneWay} 只注册指定方向。
     *
     * <p><b>反向反应保留全部增强字段</b>：旧实现用一个 14 参数的旧构造器生成反向，
     * {@code minAura}、{@code consumeTrigger}、{@code requirePlayerSource}、
     * {@code catalystCost}、{@code chainDepth} 五个字段全部丢成默认值——
     * 于是「要求最低附着 0.5」「要求玩家来源」这类限制在反向方向上凭空消失。</p>
     */
    public static void register(ElementReaction reaction) {
        if (reaction == null || reaction.getAuraElement() == null || reaction.getTriggerElement() == null) {
            return;
        }
        registerDirection(reaction);
        if (shouldRegisterReverse(reaction)) {
            registerDirection(reverseOf(reaction));
        }
    }

    /** 是否需要自动注册反向：无催化剂、非单向、且两侧元素不同 */
    private static boolean shouldRegisterReverse(ElementReaction reaction) {
        return reaction.getCatalystElements().isEmpty()
                && !reaction.isOneWay()
                && !reaction.getAuraElement().equals(reaction.getTriggerElement());
    }

    /** 生成一条反应的反向（方向互换、其余字段完全一致）；无催化剂且两侧不同时才有意义 */
    @javax.annotation.Nullable
    public static ElementReaction reverseFor(ElementReaction reaction) {
        if (reaction == null || !shouldRegisterReverse(reaction)) {
            return null;
        }
        return reverseOf(reaction);
    }

    /** 生成方向互换、其余字段完全一致的反向反应 */
    private static ElementReaction reverseOf(ElementReaction reaction) {
        return new ElementReaction(
                reaction.getTriggerElement(), reaction.getAuraElement(), null, reaction.getType(),
                reaction.getAuraCost(), reaction.getCooldownTicks(), reaction.getDuration(),
                reaction.getRadius(), reaction.getIntensity(), reaction.getDamage(),
                reaction.getApplyElement(), reaction.getApplyStacks(), reaction.getApplyDuration(),
                reaction.getPriority(), reaction.getMinAura(), reaction.isConsumeTrigger(),
                reaction.isRequirePlayerSource(), reaction.getCatalystCost(), reaction.getChainDepth(),
                true); // 反向本身标记为单向，避免注销时递归处理
    }

    private static void registerDirection(ElementReaction reaction) {
        REACTIONS.computeIfAbsent(reaction.getAuraElement(), k -> new HashMap<>())
                .computeIfAbsent(reaction.getTriggerElement(), k -> new ArrayList<>(2))
                .add(reaction);
    }

    /** 获取同一 (aura, trigger) 方向的全部候选（无则空表） */
    public static List<ElementReaction> findAll(Element aura, Element trigger) {
        if (aura == null || trigger == null) {
            return List.of();
        }
        Map<Element, List<ElementReaction>> map = REACTIONS.get(aura);
        if (map == null) {
            return List.of();
        }
        List<ElementReaction> list = map.get(trigger);
        return list == null ? List.of() : list;
    }

    /**
     * 查找目标已有元素 aura 被 trigger 触发时的<b>最优</b>反应。
     *
     * <p>候选选择规则（引擎在催化剂不足时按此语义回落）：
     * <ol>
     *   <li>催化剂齐备的三元反应优先（催化剂非空）；</li>
     *   <li>否则取优先级最高者（同优先级取注册序靠前者，保持确定性）。</li>
     * </ol>
     * 没有候选返回 null。注意：调用方若需要「催化剂不足时逐条尝试回落」，
     * 应使用 {@link #findAll} 并按 {@code reaction.getPriority()} 自排。
     * 本方法主要用于外部 API 的「是否存在反应」查询与手动触发。</p>
     */
    @javax.annotation.Nullable
    public static ElementReaction find(Element aura, Element trigger) {
        List<ElementReaction> candidates = findAll(aura, trigger);
        if (candidates.isEmpty()) {
            return null;
        }
        // 有催化剂的三元候选优先
        for (ElementReaction reaction : candidates) {
            if (!reaction.getCatalystElements().isEmpty()) {
                return reaction;
            }
        }
        // 否则取优先级最高（稳定：注册序靠前者优先）
        ElementReaction best = candidates.get(0);
        for (int i = 1; i < candidates.size(); i++) {
            ElementReaction candidate = candidates.get(i);
            if (candidate.getPriority() > best.getPriority()) {
                best = candidate;
            }
        }
        return best;
    }

    /**
     * 取消注册一条反应。
     *
     * <p>同键多条候选时移除<b>最优候选</b>（与 {@link #find} 同语义：催化剂齐备的
     * 三元优先，否则优先级最高者）；二元反应连同自动注册的反向一起移除；
     * 三元/单向反应只移除指定方向。返回被移除的反应定义，供调用方同步清理模块。</p>
     */
    @javax.annotation.Nullable
    public static ElementReaction unregister(Element aura, Element trigger) {
        if (aura == null || trigger == null) {
            return null;
        }
        // 取「应被移除」的候选：先找催化剂非空的三元（unregister 通常针对具体注册调用），
        // 否则取第一条。调用方用 TcdexReactionAPI.unregisterReaction 时语义为「移除该方向
        // 的最优候选」。
        ElementReaction removed = removeBestDirection(aura, trigger);
        if (removed == null) {
            return null;
        }
        // 反向条目由本注册表自动生成（标记为 oneWay）时，一并清理。
        // 只有被删条目无催化剂（二元）且反向是自动生成（oneWay）时才连坐，
        // 避免误删附属 mod 显式注册的独立单向反应（见审计 #20）。
        ElementReaction reverse = find(trigger, aura);
        if (reverse != null && removed.getCatalystElements().isEmpty()
                && reverse.isOneWay()
                && reverse.getType() == removed.getType()
                && !aura.equals(trigger)) {
            removeDirection(trigger, aura, reverse);
        }
        return removed;
    }

    /** 移除该方向最优候选（find 语义的反向操作），返回被移除者 */
    @javax.annotation.Nullable
    private static ElementReaction removeBestDirection(Element aura, Element trigger) {
        List<ElementReaction> candidates = findAll(aura, trigger);
        if (candidates.isEmpty()) {
            return null;
        }
        ElementReaction target = find(aura, trigger);
        if (target == null) {
            return null;
        }
        removeDirection(aura, trigger, target);
        return target;
    }

    private static void removeDirection(Element aura, Element trigger, ElementReaction reaction) {
        Map<Element, List<ElementReaction>> map = REACTIONS.get(aura);
        if (map == null) {
            return;
        }
        List<ElementReaction> list = map.get(trigger);
        if (list == null) {
            return;
        }
        list.remove(reaction);
        if (list.isEmpty()) {
            map.remove(trigger);
            if (map.isEmpty()) {
                REACTIONS.remove(aura);
            }
        }
    }

    /** 获取当前注册的全部<b>正向</b>反应（只读快照；自动生成的反向不重复列出） */
    public static Collection<ElementReaction> getAllReactions() {
        Collection<ElementReaction> reactions = new ArrayList<>();
        for (Map<Element, List<ElementReaction>> map : REACTIONS.values()) {
            for (List<ElementReaction> list : map.values()) {
                for (ElementReaction reaction : list) {
                    // 跳过自动生成的反向；显式注册的 oneWay 反应（月系回落、
                    // 雷月汲取、月蚀诅咒）与全部非 oneWay 正向保留。
                    if (!isAutoGeneratedReverse(reaction)) {
                        reactions.add(reaction);
                    }
                }
            }
        }
        return reactions;
    }

    /** 判断一条 oneWay 反应是否为自动生成的反向（其反向的原始正向存在于注册表） */
    private static boolean isAutoGeneratedReverse(ElementReaction reaction) {
        if (!reaction.isOneWay()) {
            return false;
        }
        // 自动反向的原始正向 = (trigger, aura) 方向、无催化剂、非 oneWay
        List<ElementReaction> originals = findAll(reaction.getTriggerElement(), reaction.getAuraElement());
        for (ElementReaction original : originals) {
            if (original.getCatalystElements().isEmpty() && !original.isOneWay()) {
                return true;
            }
        }
        return false;
    }

    /** 注册玩家提供的新版元素反应表 */
    public static void registerDefaultReactions() {
        // 烈日-冰影：融化 + 挂水
        register(ElementReaction.builder(Elements.SOLAR, Elements.STASIS, ReactionType.DAMAGE)
                .damage(12f)
                .cooldown(40)
                .priority(40)
                .applyElement(Elements.TIDE, 1f, 100)
                .build());

        // 烈日-水：蒸发（高倍率直伤）
        register(ElementReaction.builder(Elements.SOLAR, Elements.TIDE, ReactionType.DAMAGE)
                .damage(14f)
                .cooldown(40)
                .priority(50)
                .build());

        // 电能-水：感电（附带小范围）
        register(ElementReaction.builder(Elements.ARC, Elements.TIDE, ReactionType.DAMAGE)
                .damage(8f)
                .radius(2f)
                .cooldown(35)
                .priority(40)
                .build());

        // 冰影-水：冻结（强控制）
        register(ElementReaction.builder(Elements.STASIS, Elements.TIDE, ReactionType.CONTROL)
                .duration(80)
                .cooldown(45)
                .priority(50)
                .build());

        // 虚空-罡流：虚空扩散
        register(ElementReaction.builder(Elements.VOID, Elements.MISTFLOW, ReactionType.DIFFUSION)
                .radius(3.5f)
                .cooldown(35)
                .priority(30)
                .build());

        // 虚空-水：暗流涌动
        register(ElementReaction.builder(Elements.VOID, Elements.TIDE, ReactionType.DAMAGE)
                .damage(10f)
                .radius(2f)
                .cooldown(45)
                .priority(40)
                .build());

        // 虚空-落星：虚空结晶（给攻击者临时吸收盾）
        register(ElementReaction.builder(Elements.VOID, Elements.SINKSTAR, ReactionType.SHIELD)
                .duration(160)
                .intensity(2)
                .cooldown(55)
                .priority(60)
                .build());

        // 月-虚空-落星：月结晶（三元反应，高优先级）
        register(ElementReaction.builder(Elements.MOON, Elements.VOID, ReactionType.SHIELD)
                .catalyst(Elements.SINKSTAR)
                .duration(240)
                .intensity(3)
                .cooldown(60)
                .priority(100)
                .build());

        // 月-电能-水：月感电（三元反应，高优先级）
        register(ElementReaction.builder(Elements.MOON, Elements.ARC, ReactionType.DAMAGE)
                .catalyst(Elements.TIDE)
                .damage(14f)
                .radius(2.5f)
                .cooldown(50)
                .priority(100)
                .build());

        // 月-缚丝：蜕散
        register(ElementReaction.builder(Elements.MOON, Elements.STRAND, ReactionType.DAMAGE)
                .damage(12f)
                .cooldown(40)
                .priority(40)
                .build());

        // 冰影-电能：聚导体（增幅）
        register(ElementReaction.builder(Elements.STASIS, Elements.ARC, ReactionType.AMPLIFY)
                .duration(200)
                .intensity(2)
                .cooldown(60)
                .priority(60)
                .build());

        // 水-罡流：扩散（罡流扩散水）
        register(ElementReaction.builder(Elements.TIDE, Elements.MISTFLOW, ReactionType.DIFFUSION)
                .radius(3.5f)
                .cooldown(35)
                .priority(30)
                .build());

        // 烈日-罡流：扩散（罡流扩散烈日）
        register(ElementReaction.builder(Elements.SOLAR, Elements.MISTFLOW, ReactionType.DIFFUSION)
                .radius(3.5f)
                .cooldown(35)
                .priority(30)
                .build());

        // 月-冰影：极致冰流（强控制）
        register(ElementReaction.builder(Elements.MOON, Elements.STASIS, ReactionType.CONTROL)
                .duration(100)
                .cooldown(50)
                .priority(70)
                .build());

        // 棱镜-月：月之暗面（高倍率单体/AOE）
        register(ElementReaction.builder(Elements.PRISM, Elements.MOON, ReactionType.DAMAGE)
                .damage(18f)
                .radius(3f)
                .cooldown(60)
                .priority(90)
                .build());

        // ===== 补全：光能 × 光能 =====

        // 烈日-电能：熔爆
        register(ElementReaction.builder(Elements.SOLAR, Elements.ARC, ReactionType.DAMAGE)
                .damage(10f)
                .radius(2f)
                .cooldown(40)
                .priority(45)
                .build());

        // 烈日-虚空：湮灭
        register(ElementReaction.builder(Elements.SOLAR, Elements.VOID, ReactionType.DAMAGE)
                .damage(14f)
                .cooldown(50)
                .priority(50)
                .build());

        // 电能-虚空：雷蚀
        register(ElementReaction.builder(Elements.ARC, Elements.VOID, ReactionType.DAMAGE)
                .damage(10f)
                .radius(2f)
                .cooldown(45)
                .priority(40)
                .build());

        // ===== 补全：光能 × 暗影 =====

        // 烈日-缚丝：燃缚
        register(ElementReaction.builder(Elements.SOLAR, Elements.STRAND, ReactionType.DAMAGE)
                .damage(10f)
                .radius(1.5f)
                .cooldown(40)
                .priority(40)
                .build());

        // 烈日-月：日蚀
        register(ElementReaction.builder(Elements.SOLAR, Elements.MOON, ReactionType.DAMAGE)
                .damage(16f)
                .radius(2f)
                .cooldown(50)
                .priority(70)
                .build());

        // 电能-缚丝：雷缠
        register(ElementReaction.builder(Elements.ARC, Elements.STRAND, ReactionType.DAMAGE)
                .damage(8f)
                .radius(1.5f)
                .cooldown(40)
                .priority(40)
                .build());


        // 虚空-冰影：虚空霜
        register(ElementReaction.builder(Elements.VOID, Elements.STASIS, ReactionType.DAMAGE)
                .damage(10f)
                .radius(1.5f)
                .cooldown(45)
                .priority(45)
                .build());

        // 虚空-缚丝：虚空缚
        register(ElementReaction.builder(Elements.VOID, Elements.STRAND, ReactionType.DAMAGE)
                .damage(10f)
                .radius(1.5f)
                .cooldown(45)
                .priority(45)
                .build());


        // ===== 补全：光能 × 中性 =====

        // 烈日-落星：星火护壁
        register(ElementReaction.builder(Elements.SOLAR, Elements.SINKSTAR, ReactionType.SHIELD)
                .duration(120)
                .intensity(1)
                .cooldown(50)
                .priority(50)
                .build());

        // 电能-罡流：风暴锁链
        register(ElementReaction.builder(Elements.ARC, Elements.MISTFLOW, ReactionType.CONTROL)
                .duration(60)
                .cooldown(40)
                .priority(45)
                .build());

        // 电能-落星：雷晶护壁
        register(ElementReaction.builder(Elements.ARC, Elements.SINKSTAR, ReactionType.SHIELD)
                .duration(140)
                .intensity(2)
                .cooldown(55)
                .priority(55)
                .build());

        // ===== 补全：暗影 × 暗影 =====

        // 冰影-缚丝：霜缚
        register(ElementReaction.builder(Elements.STASIS, Elements.STRAND, ReactionType.CONTROL)
                .duration(80)
                .cooldown(45)
                .priority(50)
                .build());

        // ===== 补全：暗影 × 中性 =====

        // 冰影-罡流：冰岚
        register(ElementReaction.builder(Elements.STASIS, Elements.MISTFLOW, ReactionType.CONTROL)
                .duration(70)
                .cooldown(45)
                .priority(45)
                .build());

        // 冰影-落星：沉霜镇压
        register(ElementReaction.builder(Elements.STASIS, Elements.SINKSTAR, ReactionType.CONTROL)
                .duration(70)
                .cooldown(45)
                .priority(50)
                .build());

        // 缚丝-罡流：风缚
        register(ElementReaction.builder(Elements.STRAND, Elements.MISTFLOW, ReactionType.CONTROL)
                .duration(60)
                .cooldown(40)
                .priority(40)
                .build());

        // 缚丝-水：潮缚
        register(ElementReaction.builder(Elements.STRAND, Elements.TIDE, ReactionType.CONTROL)
                .duration(60)
                .cooldown(40)
                .priority(40)
                .build());

        // 缚丝-落星：星缚
        register(ElementReaction.builder(Elements.STRAND, Elements.SINKSTAR, ReactionType.CONTROL)
                .duration(60)
                .cooldown(45)
                .priority(45)
                .build());

        // 月-罡流：月岚
        register(ElementReaction.builder(Elements.MOON, Elements.MISTFLOW, ReactionType.DIFFUSION)
                .radius(3.5f)
                .cooldown(40)
                .priority(40)
                .build());

        // 月-水：月潮
        register(ElementReaction.builder(Elements.MOON, Elements.TIDE, ReactionType.DAMAGE)
                .damage(10f)
                .radius(2f)
                .cooldown(45)
                .priority(45)
                .build());

        // 月-落星：月星
        register(ElementReaction.builder(Elements.MOON, Elements.SINKSTAR, ReactionType.SHIELD)
                .duration(180)
                .intensity(2)
                .cooldown(55)
                .priority(65)
                .build());

        // ===== 补全：中性 × 中性 =====

        // 罡流-落星：风星
        register(ElementReaction.builder(Elements.MISTFLOW, Elements.SINKSTAR, ReactionType.DIFFUSION)
                .radius(3.5f)
                .cooldown(35)
                .priority(35)
                .build());

        // 水-落星：星潮
        register(ElementReaction.builder(Elements.TIDE, Elements.SINKSTAR, ReactionType.CONTROL)
                .duration(80)
                .cooldown(45)
                .priority(45)
                .build());

        // ===== 补全：棱镜 × 各元素（强化反应） =====

        // 棱镜-烈日：棱镜烈阳
        register(ElementReaction.builder(Elements.PRISM, Elements.SOLAR, ReactionType.DAMAGE)
                .damage(16f)
                .radius(3f)
                .cooldown(55)
                .priority(80)
                .build());

        // 棱镜-电能：棱镜感电
        register(ElementReaction.builder(Elements.PRISM, Elements.ARC, ReactionType.DAMAGE)
                .damage(14f)
                .radius(2.5f)
                .cooldown(50)
                .priority(80)
                .build());

        // 棱镜-虚空：棱镜虚空
        register(ElementReaction.builder(Elements.PRISM, Elements.VOID, ReactionType.DAMAGE)
                .damage(14f)
                .radius(2.5f)
                .cooldown(50)
                .priority(85)
                .build());

        // 棱镜-冰影：棱镜霜封
        register(ElementReaction.builder(Elements.PRISM, Elements.STASIS, ReactionType.CONTROL)
                .duration(100)
                .cooldown(55)
                .priority(80)
                .build());

        // 棱镜-缚丝：棱镜缠绕
        register(ElementReaction.builder(Elements.PRISM, Elements.STRAND, ReactionType.CONTROL)
                .duration(100)
                .cooldown(55)
                .priority(80)
                .build());

        // 棱镜-罡流：棱镜风暴
        register(ElementReaction.builder(Elements.PRISM, Elements.MISTFLOW, ReactionType.DIFFUSION)
                .radius(3.5f)
                .cooldown(45)
                .priority(75)
                .build());

        // 棱镜-水：棱镜潮汐
        register(ElementReaction.builder(Elements.PRISM, Elements.TIDE, ReactionType.DAMAGE)
                .damage(12f)
                .radius(2f)
                .cooldown(50)
                .priority(70)
                .build());

        // 棱镜-落星：棱镜结晶
        register(ElementReaction.builder(Elements.PRISM, Elements.SINKSTAR, ReactionType.SHIELD)
                .duration(200)
                .intensity(3)
                .cooldown(60)
                .priority(90)
                .build());

        // ===== 单向补充：新反应类型 / 增强触发规则 =====

        // 电弧 → 月：雷月汲取（仅当前方向，不覆盖月-电弧三元反应）
        register(ElementReaction.builder(Elements.ARC, Elements.MOON, ReactionType.LEECH)
                .damage(8f)
                .intensity(1.5f)
                .cooldown(45)
                .priority(55)
                .minAura(0.5f)
                .consumeTrigger(true)
                .oneWay(true)
                .build());

        // 虚空 → 月：月蚀诅咒（仅当前方向，要求玩家来源，最低附着 0.5）
        register(ElementReaction.builder(Elements.VOID, Elements.MOON, ReactionType.CURSE)
                .duration(120)
                .intensity(2)
                .radius(2f)
                .cooldown(50)
                .priority(60)
                .minAura(0.5f)
                .requirePlayerSource(true)
                .oneWay(true)
                .build());

        // ===== 反向补全：月为附着元素时的二元反应 =====
        // 月+电能 / 月+虚空 的反向此前只存在于三元反应（需要水/落星催化剂）：
        // 目标身上挂着月，再打电能/虚空时找不到任何二元反应。这里补上低优先级的
        // 二元回落；同一键上三元反应（催化剂齐备时）优先于二元回落触发——
        // 注册表已支持同键多候选，不再互相覆盖。

        // 月（附着）+ 电能（触发）：月雷（催化剂不足时的二元回落）
        register(ElementReaction.builder(Elements.MOON, Elements.ARC, ReactionType.DAMAGE)
                .damage(9f)
                .radius(2f)
                .cooldown(45)
                .priority(30)
                .oneWay(true)
                .build());

        // 月（附着）+ 虚空（触发）：月蚀侵蚀（催化剂不足时的二元回落）
        register(ElementReaction.builder(Elements.MOON, Elements.VOID, ReactionType.DAMAGE)
                .damage(10f)
                .radius(1.5f)
                .cooldown(50)
                .priority(30)
                .oneWay(true)
                .build());
    }
}
