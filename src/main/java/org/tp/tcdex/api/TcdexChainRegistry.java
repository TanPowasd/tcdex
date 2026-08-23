package org.tp.tcdex.api;

import net.minecraft.world.entity.LivingEntity;
import net.minecraft.world.entity.player.Player;
import net.minecraft.world.item.ItemStack;
import org.tp.tcdex.chain.ElementActionType;
import org.tp.tcdex.element.Element;

import javax.annotation.Nullable;
import java.util.ArrayList;
import java.util.Collections;
import java.util.List;

/**
 * 通用元素链注册中心。
 *
 * <p>附属 Mod 可以注册：
 * <ul>
 *   <li>通用元素链反应：自定义条件 + 内置效果/回调；</li>
 *   <li>元素行为来源：让自定义物品/技能自动计入连携链。</li>
 * </ul>
 * </p>
 */
public final class TcdexChainRegistry {

    private static final List<GenericChainReaction> REACTIONS = new ArrayList<>();
    private static final List<ElementActionSource> SOURCES = new ArrayList<>();

    private TcdexChainRegistry() {
    }

    /** 注册通用元素链反应 */
    public static synchronized void registerGenericReaction(GenericChainReaction reaction) {
        if (reaction != null) {
            REACTIONS.removeIf(r -> r.getId().equals(reaction.getId()));
            REACTIONS.add(reaction);
        }
    }

    /** 注册自定义元素行为来源 */
    public static synchronized void registerElementActionSource(ElementActionSource source) {
        if (source != null) {
            SOURCES.add(source);
        }
    }

    /** 获取全部通用元素链反应（只读） */
    public static synchronized List<GenericChainReaction> getGenericReactions() {
        return Collections.unmodifiableList(new ArrayList<>(REACTIONS));
    }

    /** 获取全部元素行为来源（只读） */
    public static synchronized List<ElementActionSource> getElementActionSources() {
        return Collections.unmodifiableList(new ArrayList<>(SOURCES));
    }

    /** 尝试从已注册来源解析本次元素行为类型；没有匹配返回 null */
    @Nullable
    public static synchronized ElementActionType resolveElementAction(Player player, ItemStack stack,
                                                                     @Nullable LivingEntity target,
                                                                     Element element) {
        for (ElementActionSource source : SOURCES) {
            if (source.matches(player, stack, target, element)) {
                return source.getActionType();
            }
        }
        return null;
    }

    // ===== v2：破绽类型化终结技注册（只新增，不改动既有签名） =====

    /**
     * 注册/覆盖破绽类型化终结技。
     *
     * <p>目标进入破绽时固化的来源元素决定命定终结技形态；
     * 键为 {@code null} 表示「无来源元素」的回落形态。内置形态见
     * {@code BreakFinisherRegistry}，此处注册可覆盖内置。</p>
     *
     * @param breakSource 破绽来源元素；null = 无来源元素（通用回落）
     * @param finisher    终结执行器
     */
    public static synchronized void registerBreakFinisher(@Nullable Element breakSource, BreakFinisher finisher) {
        org.tp.tcdex.chain.BreakFinisherRegistry.register(breakSource, finisher);
    }

    /** 注销破绽类型化终结技并恢复内置默认形态 */
    public static synchronized void unregisterBreakFinisher(@Nullable Element breakSource) {
        org.tp.tcdex.chain.BreakFinisherRegistry.unregister(breakSource);
        org.tp.tcdex.chain.BreakFinisherRegistry.reloadDefaults();
    }

    /**
     * 注册按连携元素组合匹配的终结技。
     *
     * <p>当连携链包含 {@code required} 中全部元素且目标处于破绽时，
     * 该终结技会优先于破绽来源形态被选择。</p>
     *
     * @param required 连携链必须包含的元素
     * @param finisher 终结执行器
     * @param name     显示名（弹字）
     * @param priority 数值越大越优先
     */
    public static synchronized void registerChainFinisher(List<Element> required,
                                                          BreakFinisher finisher,
                                                          String name,
                                                          int priority) {
        org.tp.tcdex.chain.BreakFinisherRegistry.registerChainFinisher(required, finisher, name, priority);
    }

    /** 设置无匹配来源/动态元素时的通用回落终结技 */
    public static synchronized void setFallbackFinisher(BreakFinisher finisher) {
        org.tp.tcdex.chain.BreakFinisherRegistry.setFallback(finisher);
    }
}
