package org.tp.tcdex.affinity;

import org.tp.tcdex.element.Element;

import javax.annotation.Nullable;
import java.util.List;

/**
 * 玩家元素亲和数据接口。
 *
 * <p>主亲和元素提供较强加成，辅助亲和最多 2 个。
 * 反应亲和：任何包含主亲和或辅助亲和的元素反应都会获得强化。</p>
 */
public interface IElementAffinity {

    @Nullable
    Element getPrimary();

    List<Element> getSecondary();

    default boolean isAffinity(Element element) {
        if (element == null) {
            return false;
        }
        if (element.equals(getPrimary())) {
            return true;
        }
        return getSecondary().contains(element);
    }

    void setPrimary(@Nullable Element element);

    void setSecondary(List<Element> elements);

    /** 对指定元素造成的伤害倍率（主 1.15，副 1.08） */
    default float getDamageMultiplier(Element element) {
        if (element == null) {
            return 1.0f;
        }
        if (element.equals(getPrimary())) {
            return 1.15f;
        }
        if (getSecondary().contains(element)) {
            return 1.08f;
        }
        return 1.0f;
    }

    /** 对包含指定元素的反应倍率（主/副都有效） */
    default float getReactionMultiplier(Element a, Element b) {
        return isAffinity(a) || isAffinity(b) ? 1.15f : 1.0f;
    }

    /** 受到亲和元素伤害的降低倍率（主 0.90，副 0.95） */
    default float getResistanceMultiplier(Element element) {
        if (element == null) {
            return 1.0f;
        }
        if (element.equals(getPrimary())) {
            return 0.90f;
        }
        if (getSecondary().contains(element)) {
            return 0.95f;
        }
        return 1.0f;
    }
}
