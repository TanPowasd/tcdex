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

    long getLastReactionTime(Element type);

    void markReaction(Element type, long gameTime);
}
