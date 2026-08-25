package org.tp.tcdex.modifier.elemental;

import org.tp.tcdex.element.Element;

import java.util.Map;

/**
 * 实体元素状态 / 附着量 / 反应冷却能力接口。
 */
public interface ElementStateHolder {

    float getElementStacks(Element type);

    int getElementDuration(Element type);

    void addElementState(Element type, float stacks, int duration);

    void clearElementState(Element type);

    Map<Element, ElementStatus> getAllElementStates();

    float getAura(Element type);

    void addAuraAmount(Element type, float amount);

    void addAura(Element type, float amount, int duration);

    float consumeAura(Element type, float amount);

    /**
     * 获取某元素与指定对手元素上次成功反应的世界时间（0 = 从未反应）。
     *
     * <p>冷却按「元素对」记录，避免同一附着元素上的不同反应互相锁定。</p>
     */
    long getReactionTime(Element type, Element other);

    /** 记录某元素对的反应时间（双向写入，任意查询顺序都能命中） */
    void markReaction(Element type, Element other, long gameTime);

    /** 最近一次参与任意反应的时间（调试/展示用） */
    long getLastReactionTime(Element type);
}
