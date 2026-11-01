package org.tp.tcdex.api;

import net.minecraft.world.entity.LivingEntity;
import net.minecraft.world.entity.player.Player;
import org.tp.tcdex.api.element.Element;
import org.tp.tcdex.api.reaction.ElementReaction;
import org.tp.tcdex.core.config.ConfigSnapshot;
import org.tp.tcdex.domain.reaction.ReactionEngine;
import org.tp.tcdex.domain.reaction.ReactionModule;
import org.tp.tcdex.domain.reaction.ReactionModuleRegistry;
import org.tp.tcdex.domain.reaction.ReactionRegistry;
import org.tp.tcdex.state.entity.ElementalEntityAccess;
import org.tp.tcdex.state.player.PlayerCombatCapability;
import org.tp.tcdex.state.player.PlayerCombatProfile;

import javax.annotation.Nullable;
import java.util.Collection;
import java.util.Collections;
import java.util.List;
import java.util.Set;

/**
 * TCDEX 元素反应对外 API 门面。
 */
public final class TcdexReactionsApi {

    private TcdexReactionsApi() {
    }

    // ===== 反应注册与查询 =====

    public static void registerReaction(ElementReaction reaction) {
        ReactionRegistry.register(reaction);
    }

    public static void registerReactionModule(ReactionModule module) {
        ReactionModuleRegistry.register(module);
    }

    @Nullable
    public static ElementReaction unregisterReaction(Element aura, Element trigger) {
        return ReactionRegistry.unregister(aura, trigger);
    }

    @Nullable
    public static ElementReaction findReaction(Element aura, Element trigger) {
        return ReactionRegistry.find(aura, trigger);
    }

    public static List<ElementReaction> findAllReactions(Element aura, Element trigger) {
        return ReactionRegistry.findAll(aura, trigger);
    }

    public static Collection<ElementReaction> getAllReactions() {
        return ReactionRegistry.allForwardReactions();
    }

    // ===== 玩家反应开关 =====

    public static boolean isReactionEnabled(Player player, ElementReaction reaction) {
        if (player == null || reaction == null) {
            return true;
        }
        PlayerCombatProfile profile = PlayerCombatCapability.getOrNull(player);
        return profile == null || profile.isReactionEnabled(reaction.reactionId());
    }

    public static void enableReaction(Player player, ElementReaction reaction) {
        if (player != null && reaction != null) {
            PlayerCombatCapability.get(player).ifPresent(p -> p.enableReaction(reaction.reactionId()));
        }
    }

    public static void disableReaction(Player player, ElementReaction reaction) {
        if (player != null && reaction != null) {
            PlayerCombatCapability.get(player).ifPresent(p -> p.disableReaction(reaction.reactionId()));
        }
    }

    public static Set<String> getDisabledReactions(Player player) {
        PlayerCombatProfile profile = PlayerCombatCapability.getOrNull(player);
        return profile == null ? Collections.emptySet() : profile.disabledReactions();
    }

    // ===== 手动触发与附着量操作 =====

    public static boolean triggerReaction(LivingEntity target, Element aura, Element trigger,
                                          @Nullable LivingEntity source) {
        ElementReaction reaction = ReactionRegistry.find(aura, trigger);
        return reaction != null && ReactionEngine.triggerReaction(target, reaction, source);
    }

    public static void tryTriggerReaction(LivingEntity target, Element trigger, @Nullable LivingEntity source) {
        ReactionEngine.tryTriggerReaction(target, trigger, source);
    }

    public static float getAura(LivingEntity entity, Element element) {
        return ElementalEntityAccess.of(entity).getAura(element);
    }

    public static void addAura(LivingEntity entity, Element element, float amount, int duration) {
        ElementalEntityAccess.of(entity).addElementState(element, amount, duration);
    }

    public static float consumeAura(LivingEntity entity, Element element, float amount) {
        return ElementalEntityAccess.of(entity).consumeAura(element, amount);
    }

    public static void clearAura(LivingEntity entity, Element element) {
        ElementalEntityAccess.of(entity).clearElementState(element);
    }

    public static boolean isEnabled() {
        return ReactionEngine.isEnabled();
    }

    public static float getAuraDecayPerTick() {
        return ConfigSnapshot.get().elements().auraDecayPerTick();
    }
}
