package org.tp.tcdex.affinity;

import org.tp.tcdex.element.Element;

import javax.annotation.Nullable;
import java.util.ArrayList;
import java.util.Collections;
import java.util.List;

/**
 * 玩家元素亲和默认实现。
 */
public class PlayerElementAffinity implements IElementAffinity {

    @Nullable
    private Element primary;
    private final List<Element> secondary = new ArrayList<>();

    @Override
    @Nullable
    public Element getPrimary() {
        return primary;
    }

    @Override
    public List<Element> getSecondary() {
        return Collections.unmodifiableList(secondary);
    }

    @Override
    public void setPrimary(@Nullable Element element) {
        this.primary = element;
    }

    @Override
    public void setSecondary(List<Element> elements) {
        secondary.clear();
        if (elements == null) {
            return;
        }
        for (Element element : elements) {
            if (element != null && !element.equals(primary) && !secondary.contains(element) && secondary.size() < 2) {
                secondary.add(element);
            }
        }
    }
}
