package org.tp.tcdex.integration.tinkers.modifier.hook;

import net.minecraft.world.entity.LivingEntity;
import org.tp.tcdex.api.reaction.ElementReaction;
import slimeknights.tconstruct.library.modifiers.ModifierEntry;
import slimeknights.tconstruct.library.tools.nbt.IToolStackView;

import javax.annotation.Nullable;
import java.util.Collection;

/**
 * 元素反应 Hook：词条调整反应消耗、时长、范围、强度、伤害、冷却并接收反应完成回调。
 */
public interface ReactionModifierHook {

    default float modifyReactionAuraCost(IToolStackView tool, ModifierEntry modifier, ElementReaction reaction, float auraCost) {
        return auraCost;
    }

    default float modifyReactionDuration(IToolStackView tool, ModifierEntry modifier, ElementReaction reaction, float duration) {
        return duration;
    }

    default float modifyReactionRadius(IToolStackView tool, ModifierEntry modifier, ElementReaction reaction, float radius) {
        return radius;
    }

    default float modifyReactionIntensity(IToolStackView tool, ModifierEntry modifier, ElementReaction reaction, float intensity) {
        return intensity;
    }

    default float modifyReactionDamage(IToolStackView tool, ModifierEntry modifier, ElementReaction reaction, float damage) {
        return damage;
    }

    default int modifyReactionCooldown(IToolStackView tool, ModifierEntry modifier, ElementReaction reaction, int cooldown) {
        return cooldown;
    }

    default void onReactionTriggered(IToolStackView tool, ModifierEntry modifier, LivingEntity target,
                                     ElementReaction reaction, @Nullable LivingEntity source, float finalIntensity) {
    }

    record AllMerger(Collection<ReactionModifierHook> modules) implements ReactionModifierHook {
        @Override
        public float modifyReactionAuraCost(IToolStackView tool, ModifierEntry modifier, ElementReaction reaction, float auraCost) {
            for (ReactionModifierHook module : modules) {
                auraCost = module.modifyReactionAuraCost(tool, modifier, reaction, auraCost);
            }
            return auraCost;
        }

        @Override
        public float modifyReactionDuration(IToolStackView tool, ModifierEntry modifier, ElementReaction reaction, float duration) {
            for (ReactionModifierHook module : modules) {
                duration = module.modifyReactionDuration(tool, modifier, reaction, duration);
            }
            return duration;
        }

        @Override
        public float modifyReactionRadius(IToolStackView tool, ModifierEntry modifier, ElementReaction reaction, float radius) {
            for (ReactionModifierHook module : modules) {
                radius = module.modifyReactionRadius(tool, modifier, reaction, radius);
            }
            return radius;
        }

        @Override
        public float modifyReactionIntensity(IToolStackView tool, ModifierEntry modifier, ElementReaction reaction, float intensity) {
            for (ReactionModifierHook module : modules) {
                intensity = module.modifyReactionIntensity(tool, modifier, reaction, intensity);
            }
            return intensity;
        }

        @Override
        public float modifyReactionDamage(IToolStackView tool, ModifierEntry modifier, ElementReaction reaction, float damage) {
            for (ReactionModifierHook module : modules) {
                damage = module.modifyReactionDamage(tool, modifier, reaction, damage);
            }
            return damage;
        }

        @Override
        public int modifyReactionCooldown(IToolStackView tool, ModifierEntry modifier, ElementReaction reaction, int cooldown) {
            for (ReactionModifierHook module : modules) {
                cooldown = module.modifyReactionCooldown(tool, modifier, reaction, cooldown);
            }
            return cooldown;
        }

        @Override
        public void onReactionTriggered(IToolStackView tool, ModifierEntry modifier, LivingEntity target,
                                        ElementReaction reaction, @Nullable LivingEntity source, float finalIntensity) {
            for (ReactionModifierHook module : modules) {
                module.onReactionTriggered(tool, modifier, target, reaction, source, finalIntensity);
            }
        }
    }
}
