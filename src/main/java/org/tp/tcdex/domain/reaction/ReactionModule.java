package org.tp.tcdex.domain.reaction;

import org.tp.tcdex.api.reaction.ElementReaction;

/**
 * 元素反应效果模块契约（支持内置 11 种反应类型与附属 Mod 自定义模块）。
 */
public interface ReactionModule {

    ElementReaction reaction();

    default boolean canTrigger(ReactionContext context) {
        return true;
    }

    default void onTrigger(ReactionContext context) {
    }

    default float modifyDamage(ReactionContext context, float damage) {
        return damage;
    }

    default int modifyDuration(ReactionContext context, int duration) {
        return duration;
    }

    default float modifyRadius(ReactionContext context, float radius) {
        return radius;
    }

    default float modifyIntensity(ReactionContext context, float intensity) {
        return intensity;
    }

    default int modifyCooldown(ReactionContext context, int cooldown) {
        return cooldown;
    }

    default float modifyAuraCost(ReactionContext context, float auraCost) {
        return auraCost;
    }
}
