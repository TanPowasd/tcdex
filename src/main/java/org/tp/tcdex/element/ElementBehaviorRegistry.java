package org.tp.tcdex.element;

import java.util.Map;
import java.util.HashMap;

/**
 * 元素行为注册中心。
 */
public final class ElementBehaviorRegistry {

    private static final Map<Element, ElementBehavior> BEHAVIORS = new HashMap<>();

    private static final ElementBehavior DEFAULT = new ElementBehavior() {
    };

    static {
        DefaultElementBehaviors.registerAll();
    }

    private ElementBehaviorRegistry() {
    }

    public static void register(Element type, ElementBehavior behavior) {
        if (type != null && behavior != null) {
            BEHAVIORS.put(type, behavior);
        }
    }

    public static ElementBehavior get(Element type) {
        return BEHAVIORS.getOrDefault(type, DEFAULT);
    }
}
