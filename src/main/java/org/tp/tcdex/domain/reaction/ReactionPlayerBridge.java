package org.tp.tcdex.domain.reaction;

import net.minecraft.world.entity.LivingEntity;
import net.minecraft.world.entity.player.Player;
import org.tp.tcdex.api.element.Element;
import org.tp.tcdex.api.reaction.ElementReaction;

import java.util.Objects;

/**
 * 反应子域向高层成长/连携子域的单向解耦桥接。
 *
 * <p>使 {@code domain.reaction} 不反向依赖 {@code domain.progression} 与 {@code domain.chain}，
 * 在无推进服务（如独立单元测试）下安全退化为单位乘数 1.0f。</p>
 */
public interface ReactionPlayerBridge {

    ReactionPlayerBridge NOOP = new ReactionPlayerBridge() {};

    final class Holder {
        private static volatile ReactionPlayerBridge current = NOOP;
    }

    static ReactionPlayerBridge get() {
        return Holder.current;
    }

    static void bind(ReactionPlayerBridge bridge) {
        Holder.current = Objects.requireNonNull(bridge, "bridge");
    }

    default float scalarMasteryDamageMult(Player player) { return 1.0f; }
    default float scalarMasteryDurationMult(Player player) { return 1.0f; }
    default float scalarMasteryRadiusBonus(Player player) { return 0.0f; }
    default float scalarMasteryCooldownMult(Player player) { return 1.0f; }
    default float scalarMasteryAuraCostMult(Player player) { return 1.0f; }

    default float affinityReactionDamageMult(Player player, Element aura, Element trigger) { return 1.0f; }
    default float resonanceReactionDamageMult(Player player) { return 1.0f; }
    default float resonanceStatusDurationMult(Player player) { return 1.0f; }

    default float treeReactionDamageMult(Player player, Element aura, Element trigger) { return 1.0f; }
    default float treeStatusDurationMult(Player player, Element element) { return 1.0f; }

    default void onReactionCompleted(Player player, LivingEntity target, ElementReaction reaction) {}
}
