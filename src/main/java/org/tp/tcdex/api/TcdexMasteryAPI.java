package org.tp.tcdex.api;

import net.minecraft.world.entity.player.Player;
import org.tp.tcdex.element.Element;
import org.tp.tcdex.mastery.ElementMasteryManager;
import org.tp.tcdex.mastery.ElementMasteryNode;
import org.tp.tcdex.mastery.ElementMasteryTreeRegistry;

import java.util.List;

/**
 * 元素精通树对外 API。
 */
public final class TcdexMasteryAPI {

    private TcdexMasteryAPI() {
    }

    public static float getXp(Player player, Element element) {
        return ElementMasteryManager.getXp(player, element);
    }

    public static void addXp(Player player, Element element, float amount) {
        ElementMasteryManager.addXp(player, element, amount);
    }

    public static void setXp(Player player, Element element, float xp) {
        ElementMasteryManager.setXp(player, element, xp);
    }

    public static boolean unlockNode(Player player, Element element, String nodeId) {
        return ElementMasteryManager.unlockNode(player, element, nodeId);
    }

    public static boolean isUnlocked(Player player, Element element, String nodeId) {
        return ElementMasteryManager.isUnlocked(player, element, nodeId);
    }

    public static List<String> getUnlocked(Player player, Element element) {
        return ElementMasteryManager.getUnlocked(player, element);
    }

    public static List<ElementMasteryNode> getTree(Element element) {
        return ElementMasteryTreeRegistry.getTree(element);
    }

    public static void resetTree(Player player, Element element) {
        ElementMasteryManager.resetTree(player, element);
    }
}
