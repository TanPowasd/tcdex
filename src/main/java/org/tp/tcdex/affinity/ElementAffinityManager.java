package org.tp.tcdex.affinity;

import net.minecraft.world.entity.player.Player;
import org.tp.tcdex.element.Element;

import javax.annotation.Nullable;
import java.util.List;

/**
 * 元素亲和管理器。
 */
public final class ElementAffinityManager {

    private ElementAffinityManager() {
    }

    public static IElementAffinity get(Player player) {
        return PlayerAffinityCapability.get(player).orElse(null);
    }

    public static void setPrimary(Player player, @Nullable Element element) {
        IElementAffinity affinity = get(player);
        if (affinity != null) {
            affinity.setPrimary(element);
        }
    }

    public static void setSecondaries(Player player, List<Element> elements) {
        IElementAffinity affinity = get(player);
        if (affinity != null) {
            affinity.setSecondary(elements);
        }
    }

    public static float getDamageMultiplier(Player player, @Nullable Element element) {
        IElementAffinity affinity = get(player);
        return affinity == null ? 1.0f : affinity.getDamageMultiplier(element);
    }

    public static float getReactionMultiplier(Player player, @Nullable Element a, @Nullable Element b) {
        IElementAffinity affinity = get(player);
        return affinity == null ? 1.0f : affinity.getReactionMultiplier(a, b);
    }

    public static float getResistanceMultiplier(Player player, @Nullable Element element) {
        IElementAffinity affinity = get(player);
        return affinity == null ? 1.0f : affinity.getResistanceMultiplier(element);
    }
}
