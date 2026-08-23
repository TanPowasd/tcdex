package org.tp.tcdex.element;

/**
 * 元素关键词处理器。
 */
public interface ElementKeywordHandler {

    /**
     * 修改受击伤害倍率。
     *
     * @return 修改后的伤害值
     */
    float modifyHurt(ElementKeywordContext context);

    /**
     * 受击后执行范围效果（Volatile / Jolt / Refract 等）。
     *
     * @return 需要追加到本次受击伤害的额外伤害
     */
    default float onHurtEffect(ElementKeywordContext context) {
        return 0.0f;
    }
}
