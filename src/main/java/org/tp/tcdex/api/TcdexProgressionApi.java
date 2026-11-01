package org.tp.tcdex.api;

import net.minecraft.world.entity.player.Player;
import org.tp.tcdex.api.element.Element;
import org.tp.tcdex.domain.progression.AffinityService;
import org.tp.tcdex.domain.progression.ElementEnergyService;
import org.tp.tcdex.domain.progression.ElementMasteryNode;
import org.tp.tcdex.domain.progression.ElementMasteryTreeRegistry;
import org.tp.tcdex.domain.progression.ElementMasteryTreeService;
import org.tp.tcdex.domain.progression.PersonalAffinityResonance;
import org.tp.tcdex.domain.progression.ScalarMasteryService;
import org.tp.tcdex.domain.progression.TranscendenceService;
import org.tp.tcdex.domain.shield.PlayerOvershieldService;

import javax.annotation.Nullable;
import java.util.List;
import java.util.Set;

/**
 * TCDEX 玩家成长与战斗资源系统（亲和、共鸣、标量精通、精通树、元素能量、超越、外层护盾）统一对外 API 门面。
 */
public final class TcdexProgressionApi {

    private TcdexProgressionApi() {
    }

    // ===== 元素亲和与共鸣 =====

    @Nullable
    public static Element getPrimaryAffinity(Player player) {
        return AffinityService.getPrimary(player);
    }

    public static void setPrimaryAffinity(Player player, @Nullable Element element) {
        AffinityService.setPrimary(player, element);
    }

    public static List<Element> getSecondaryAffinities(Player player) {
        return AffinityService.getSecondaries(player);
    }

    public static void setSecondaryAffinities(Player player, List<Element> elements) {
        AffinityService.setSecondaries(player, elements);
    }

    public static float getAffinityDamageMultiplier(Player player, @Nullable Element element) {
        return AffinityService.getDamageDealtMultiplier(player, element);
    }

    public static float getAffinityReactionMultiplier(Player player, @Nullable Element a, @Nullable Element b) {
        return AffinityService.getReactionDamageMultiplier(player, a, b);
    }

    public static float getAffinityResistanceMultiplier(Player player, @Nullable Element element) {
        return AffinityService.getDamageTakenMultiplier(player, element);
    }

    public static List<PersonalAffinityResonance.Resonance> getActiveResonances(Player player) {
        return PersonalAffinityResonance.getActive(player);
    }

    public static void registerResonance(PersonalAffinityResonance.Resonance resonance) {
        PersonalAffinityResonance.register(resonance);
    }

    // ===== 标量元素精通（Elemental Mastery） =====

    public static int getTotalMastery(Player player) {
        return ScalarMasteryService.getTotalMastery(player);
    }

    public static int getBaseMastery(Player player) {
        return ScalarMasteryService.getBaseMastery(player);
    }

    public static void setBaseMastery(Player player, int value) {
        ScalarMasteryService.setBaseMastery(player, value);
    }

    public static void addBaseMastery(Player player, int amount) {
        ScalarMasteryService.addBaseMastery(player, amount);
    }

    // ===== 元素精通树 =====

    public static float getMasteryXp(Player player, Element element) {
        return ElementMasteryTreeService.getXp(player, element);
    }

    public static void addMasteryXp(Player player, Element element, float amount) {
        ElementMasteryTreeService.addXp(player, element, amount);
    }

    public static void setMasteryXp(Player player, Element element, float xp) {
        ElementMasteryTreeService.setXp(player, element, xp);
    }

    public static boolean unlockMasteryNode(Player player, Element element, String nodeId) {
        return ElementMasteryTreeService.unlockNode(player, element, nodeId);
    }

    public static boolean isMasteryNodeUnlocked(Player player, Element element, String nodeId) {
        return ElementMasteryTreeService.isUnlocked(player, element, nodeId);
    }

    public static Set<String> getUnlockedMasteryNodes(Player player, Element element) {
        return ElementMasteryTreeService.getUnlockedNodes(player, element);
    }

    public static List<ElementMasteryNode> getMasteryTree(Element element) {
        return ElementMasteryTreeRegistry.getTree(element);
    }

    public static void registerMasteryNode(Element element, ElementMasteryNode node) {
        ElementMasteryTreeRegistry.registerNode(element, node);
    }

    public static void resetMasteryTree(Player player, Element element) {
        ElementMasteryTreeService.resetTree(player, element);
    }

    // ===== 元素能量与爆发 =====

    public static float getElementEnergy(Player player) {
        return ElementEnergyService.getEnergy(player);
    }

    public static void setElementEnergy(Player player, float value) {
        ElementEnergyService.setEnergy(player, value);
    }

    public static void addElementEnergy(Player player, float amount) {
        ElementEnergyService.addEnergy(player, amount);
    }

    public static float getRechargeEfficiency(Player player) {
        return ElementEnergyService.getRechargeEfficiency(player);
    }

    public static void setBaseRechargeEfficiency(Player player, float value) {
        ElementEnergyService.setRechargeEfficiency(player, value);
    }

    public static boolean tryActivateElementBurst(Player player) {
        return player != null && ElementEnergyService.tryActivateBurst(player, player.level().getGameTime());
    }

    // ===== 超越（Transcendence） =====

    public static float getTranscendenceLight(Player player) {
        return TranscendenceService.getLightEnergy(player);
    }

    public static float getTranscendenceDark(Player player) {
        return TranscendenceService.getDarkEnergy(player);
    }

    public static void setTranscendenceLight(Player player, float value) {
        TranscendenceService.setLightEnergy(player, value);
    }

    public static void setTranscendenceDark(Player player, float value) {
        TranscendenceService.setDarkEnergy(player, value);
    }

    public static boolean isTranscendenceActive(Player player) {
        return player != null && TranscendenceService.isActive(player, player.level().getGameTime());
    }

    public static boolean tryActivateTranscendence(Player player) {
        return player != null && TranscendenceService.tryActivate(player, player.level().getGameTime());
    }

    // ===== 玩家外层回复护盾 =====

    public static float getPlayerOvershield(Player player) {
        return PlayerOvershieldService.getShield(player);
    }

    public static float getPlayerMaxOvershield(Player player) {
        return PlayerOvershieldService.getMaxShield(player);
    }

    public static void setPlayerOvershield(Player player, float value) {
        PlayerOvershieldService.setShield(player, value);
    }
}
