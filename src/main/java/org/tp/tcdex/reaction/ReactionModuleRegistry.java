package org.tp.tcdex.reaction;

import org.tp.tcdex.element.Element;
import org.tp.tcdex.reaction.module.AmplifyReactionModule;
import org.tp.tcdex.reaction.module.BuffReactionModule;
import org.tp.tcdex.reaction.module.ControlReactionModule;
import org.tp.tcdex.reaction.module.CurseReactionModule;
import org.tp.tcdex.reaction.module.DamageReactionModule;
import org.tp.tcdex.reaction.module.DiffusionReactionModule;
import org.tp.tcdex.reaction.module.LeechReactionModule;
import org.tp.tcdex.reaction.module.NovaReactionModule;
import org.tp.tcdex.reaction.module.PurifyReactionModule;
import org.tp.tcdex.reaction.module.ShieldReactionModule;
import org.tp.tcdex.reaction.module.VitalityReactionModule;

import java.util.ArrayList;
import java.util.List;
import java.util.Map;
import java.util.HashMap;

/**
 * 元素反应模块注册中心。
 *
 * <p>每个反应对应一个 {@link ElementReactionModule} 实现，内置模块在类加载时
 * 根据 {@link ElementReactionRegistry} 中的反应定义自动生成。</p>
 *
 * <p><b>同一 (aura, trigger) 键可容纳多个模块</b>：三元反应与二元回落同键共存时，
 * 各自按类型（{@link ReactionType}）匹配自己的模块——例如 (MOON, VOID) 同时有
 * SHIELD 的月结晶与 DAMAGE 的月蚀侵蚀，触发哪条就用哪条的模块。</p>
 */
public final class ReactionModuleRegistry {

    private static final Map<Element, Map<Element, List<ElementReactionModule>>> MODULES = new HashMap<>();

    static {
        for (ElementReaction reaction : ElementReactionRegistry.getAllReactions()) {
            register(createModule(reaction));
        }
    }

    private ReactionModuleRegistry() {
    }

    public static void register(ElementReactionModule module) {
        if (module == null || module.getReaction() == null) {
            return;
        }
        Element aura = module.getReaction().getAuraElement();
        Element trigger = module.getReaction().getTriggerElement();
        MODULES.computeIfAbsent(aura, k -> new HashMap<>())
                .computeIfAbsent(trigger, k -> new ArrayList<>(2))
                .add(module);
    }

    /** 按类型查找模块；同键同类型时取第一条（重复注册保护：同键同类型去重） */
    @javax.annotation.Nullable
    public static ElementReactionModule find(Element aura, Element trigger, ReactionType type) {
        if (aura == null || trigger == null) {
            return null;
        }
        List<ElementReactionModule> list = MODULES.getOrDefault(aura, Map.of()).get(trigger);
        if (list == null) {
            return null;
        }
        for (ElementReactionModule module : list) {
            if (module.getReaction().getType() == type) {
                return module;
            }
        }
        return null;
    }

    /** 如果指定反应还没有同类型模块，按反应类型注册一个默认模块 */
    public static void ensure(ElementReaction reaction) {
        if (reaction == null) {
            return;
        }
        if (find(reaction.getAuraElement(), reaction.getTriggerElement(), reaction.getType()) == null) {
            register(createModule(reaction));
        }
    }

    /** 获取已有同类型模块；没有时按反应类型创建一个临时模块（如岚流通用扩散） */
    public static ElementReactionModule getOrCreate(ElementReaction reaction) {
        if (reaction == null) {
            return null;
        }
        ElementReactionModule existing = find(reaction.getAuraElement(), reaction.getTriggerElement(),
                reaction.getType());
        return existing != null ? existing : createModule(reaction);
    }

    /** 取消注册指定方向的同类型模块 */
    public static void unregister(Element aura, Element trigger, ReactionType type) {
        if (aura == null || trigger == null) {
            return;
        }
        Map<Element, List<ElementReactionModule>> map = MODULES.get(aura);
        if (map == null) {
            return;
        }
        List<ElementReactionModule> list = map.get(trigger);
        if (list == null) {
            return;
        }
        list.removeIf(module -> module.getReaction().getType() == type);
        if (list.isEmpty()) {
            map.remove(trigger);
            if (map.isEmpty()) {
                MODULES.remove(aura);
            }
        }
    }

    private static ElementReactionModule createModule(ElementReaction reaction) {
        return switch (reaction.getType()) {
            case DAMAGE -> new DamageReactionModule(reaction);
            case CONTROL -> new ControlReactionModule(reaction);
            case AMPLIFY -> new AmplifyReactionModule(reaction);
            case SHIELD -> new ShieldReactionModule(reaction);
            case DIFFUSION -> new DiffusionReactionModule(reaction);
            case CURSE -> new CurseReactionModule(reaction);
            case LEECH -> new LeechReactionModule(reaction);
            case BUFF -> new BuffReactionModule(reaction);
            case NOVA -> new NovaReactionModule(reaction);
            case PURIFY -> new PurifyReactionModule(reaction);
            case VITALITY -> new VitalityReactionModule(reaction);
        };
    }
}
