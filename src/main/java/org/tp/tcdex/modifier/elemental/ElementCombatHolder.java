package org.tp.tcdex.modifier.elemental;

import org.tp.tcdex.element.Element;

import javax.annotation.Nullable;

/**
 * 实体失衡 / 破绽 / 元素适应能力接口。
 */
public interface ElementCombatHolder {

    float getImbalance();

    void addImbalance(float amount);

    /**
     * 带<b>来源元素</b>的失衡积累：失衡满进入破绽时，按该元素触发对应的
     * <b>破绽类型</b>效果（烈日=燃尽、冰影=脆裂、动能=防御崩坏……见 Mixin 结算）。
     *
     * @param source 本次失衡来源元素；动能攻击请显式传 {@link Element#KINETIC}
     */
    default void addImbalance(float amount, @Nullable Element source) {
        addImbalance(amount);
    }

    /**
     * 当前破绽的来源元素（决定破绽类型）。仅在 {@link #isBroken()} 为 true 时有意义；
     * 单参数 {@link #addImbalance(float)} 路径不记录来源。
     */
    @Nullable
    default Element getBreakSource() {
        return null;
    }

    void resetImbalance();

    int getBreakTicks();

    void setBreakTicks(int ticks);

    float getElementAdaptation(Element type);

    void addElementAdaptation(Element type, float amount);
}
