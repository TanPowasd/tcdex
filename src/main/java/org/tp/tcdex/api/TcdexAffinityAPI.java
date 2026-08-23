package org.tp.tcdex.api;

import net.minecraft.world.entity.player.Player;
import org.tp.tcdex.affinity.AffinityResonanceManager;
import org.tp.tcdex.affinity.ElementAffinityManager;
import org.tp.tcdex.affinity.IElementAffinity;
import org.tp.tcdex.affinity.PlayerAffinityCapability;
import org.tp.tcdex.element.Element;

import javax.annotation.Nullable;
import java.util.List;

/**
 * 元素亲和对外 API。
 */
public final class TcdexAffinityAPI {

    private TcdexAffinityAPI() {
    }

    public static IElementAffinity get(Player player) {
        return PlayerAffinityCapability.get(player).orElse(null);
    }

    public static void setPrimary(Player player, @Nullable Element element) {
        ElementAffinityManager.setPrimary(player, element);
    }

    public static void setSecondary(Player player, List<Element> elements) {
        ElementAffinityManager.setSecondaries(player, elements);
    }

    public static float getDamageMultiplier(Player player, @Nullable Element element) {
        return ElementAffinityManager.getDamageMultiplier(player, element);
    }

    public static float getReactionMultiplier(Player player, @Nullable Element a, @Nullable Element b) {
        return ElementAffinityManager.getReactionMultiplier(player, a, b);
    }

    public static float getResistanceMultiplier(Player player, @Nullable Element element) {
        return ElementAffinityManager.getResistanceMultiplier(player, element);
    }

    /** 获取玩家当前激活的全部元素共鸣 */
    public static List<AffinityResonanceManager.ActiveResonance> getActiveResonances(Player player) {
        return AffinityResonanceManager.getActive(player);
    }

    /** 获取玩家当前激活的元素共鸣 id 列表 */
    public static List<String> getActiveResonanceIds(Player player) {
        return AffinityResonanceManager.getActiveIds(player);
    }
}
