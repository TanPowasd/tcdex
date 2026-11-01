package org.tp.tcdex.domain.progression;

import net.minecraft.world.entity.player.Player;
import org.tp.tcdex.api.element.Element;
import org.tp.tcdex.state.player.PlayerCombatCapability;
import org.tp.tcdex.state.player.PlayerCombatProfile;

import javax.annotation.Nullable;
import java.util.ArrayList;
import java.util.LinkedHashSet;
import java.util.List;
import java.util.Set;

/**
 * 玩家主/副元素亲和属性与伤害减免/反应加成服务。
 */
public final class AffinityService {

    public static final float PRIMARY_DAMAGE_MULTIPLIER = 1.15f;
    public static final float PRIMARY_TAKEN_MULTIPLIER = 0.90f;
    public static final float SECONDARY_DAMAGE_MULTIPLIER = 1.08f;
    public static final float SECONDARY_TAKEN_MULTIPLIER = 0.95f;
    public static final float REACTION_DAMAGE_MULTIPLIER = 1.15f;

    private AffinityService() {
    }

    @Nullable
    public static Element getPrimary(@Nullable Player player) {
        PlayerCombatProfile profile = PlayerCombatCapability.getOrNull(player);
        return profile == null ? null : profile.primaryAffinity();
    }

    public static void setPrimary(@Nullable Player player, @Nullable Element element) {
        PlayerCombatProfile profile = PlayerCombatCapability.getOrNull(player);
        if (profile != null) {
            profile.setPrimaryAffinity(element);
            if (element != null) {
                PersonalAffinityResonance.playActivationEffect(player);
            }
        }
    }

    public static List<Element> getSecondaries(@Nullable Player player) {
        PlayerCombatProfile profile = PlayerCombatCapability.getOrNull(player);
        return profile == null ? List.of() : profile.secondaryAffinities();
    }

    public static void setSecondaries(@Nullable Player player, @Nullable List<Element> elements) {
        PlayerCombatProfile profile = PlayerCombatCapability.getOrNull(player);
        if (profile != null) {
            profile.setSecondaryAffinities(elements);
            if (elements != null && !elements.isEmpty()) {
                PersonalAffinityResonance.playActivationEffect(player);
            }
        }
    }

    public static boolean addSecondary(@Nullable Player player, @Nullable Element element) {
        PlayerCombatProfile profile = PlayerCombatCapability.getOrNull(player);
        if (profile == null || element == null || element.equals(profile.primaryAffinity())) {
            return false;
        }
        List<Element> current = new ArrayList<>(profile.secondaryAffinities());
        if (current.contains(element) || current.size() >= 2) {
            return false;
        }
        current.add(element);
        profile.setSecondaryAffinities(current);
        PersonalAffinityResonance.playActivationEffect(player);
        return true;
    }

    public static boolean removeSecondary(@Nullable Player player, @Nullable Element element) {
        PlayerCombatProfile profile = PlayerCombatCapability.getOrNull(player);
        if (profile == null || element == null) {
            return false;
        }
        List<Element> current = new ArrayList<>(profile.secondaryAffinities());
        if (!current.remove(element)) {
            return false;
        }
        profile.setSecondaryAffinities(current);
        return true;
    }

    public static void clearAll(@Nullable Player player) {
        PlayerCombatProfile profile = PlayerCombatCapability.getOrNull(player);
        if (profile != null) {
            profile.setPrimaryAffinity(null);
            profile.setSecondaryAffinities(List.of());
        }
    }

    public static Set<Element> getAllAffinities(@Nullable Player player) {
        PlayerCombatProfile profile = PlayerCombatCapability.getOrNull(player);
        if (profile == null) {
            return Set.of();
        }
        Set<Element> all = new LinkedHashSet<>(3);
        if (profile.primaryAffinity() != null) {
            all.add(profile.primaryAffinity());
        }
        all.addAll(profile.secondaryAffinities());
        return all;
    }

    public static boolean hasAffinity(@Nullable Player player, @Nullable Element element) {
        return element != null && getAllAffinities(player).contains(element);
    }

    public static float getDamageDealtMultiplier(@Nullable Player player, @Nullable Element element) {
        if (player == null || element == null) {
            return 1.0f;
        }
        PlayerCombatProfile profile = PlayerCombatCapability.getOrNull(player);
        if (profile == null) {
            return 1.0f;
        }
        if (element.equals(profile.primaryAffinity())) {
            return PRIMARY_DAMAGE_MULTIPLIER;
        }
        if (profile.secondaryAffinities().contains(element)) {
            return SECONDARY_DAMAGE_MULTIPLIER;
        }
        return 1.0f;
    }

    public static float getDamageTakenMultiplier(@Nullable Player player, @Nullable Element element) {
        if (player == null || element == null) {
            return 1.0f;
        }
        PlayerCombatProfile profile = PlayerCombatCapability.getOrNull(player);
        if (profile == null) {
            return 1.0f;
        }
        if (element.equals(profile.primaryAffinity())) {
            return PRIMARY_TAKEN_MULTIPLIER;
        }
        if (profile.secondaryAffinities().contains(element)) {
            return SECONDARY_TAKEN_MULTIPLIER;
        }
        return 1.0f;
    }

    public static float getReactionDamageMultiplier(@Nullable Player player,
                                                    @Nullable Element aura,
                                                    @Nullable Element trigger) {
        if (player == null) {
            return 1.0f;
        }
        if (hasAffinity(player, aura) || hasAffinity(player, trigger)) {
            return REACTION_DAMAGE_MULTIPLIER;
        }
        return 1.0f;
    }
}
