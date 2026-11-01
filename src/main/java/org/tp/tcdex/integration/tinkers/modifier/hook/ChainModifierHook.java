package org.tp.tcdex.integration.tinkers.modifier.hook;

import net.minecraft.world.entity.LivingEntity;
import org.tp.tcdex.api.chain.ChordDescriptor;
import org.tp.tcdex.api.chain.ElementActionType;
import org.tp.tcdex.api.element.Element;
import slimeknights.tconstruct.library.modifiers.ModifierEntry;
import slimeknights.tconstruct.library.tools.nbt.IToolStackView;

import javax.annotation.Nullable;
import java.util.Collection;

/**
 * 原命连携 v3 Hook：词条调整协奏值获取、和弦技能参数、终章余韵时长及命定终结技回调。
 */
public interface ChainModifierHook {

    default float modifyConcertoGain(IToolStackView tool, ModifierEntry modifier,
                                     Element element, ElementActionType actionType, float concerto) {
        return concerto;
    }

    default float modifyChordDamage(IToolStackView tool, ModifierEntry modifier,
                                    ChordDescriptor chord, float damage) {
        return damage;
    }

    default float modifyChordRadius(IToolStackView tool, ModifierEntry modifier,
                                    ChordDescriptor chord, float radius) {
        return radius;
    }

    default int modifyChordCooldown(IToolStackView tool, ModifierEntry modifier, int cooldown) {
        return cooldown;
    }

    default int modifyFinaleBuffDuration(IToolStackView tool, ModifierEntry modifier, int duration) {
        return duration;
    }

    default float modifyFinisherDamage(IToolStackView tool, ModifierEntry modifier, float damage) {
        return damage;
    }

    default float modifyFinisherRadius(IToolStackView tool, ModifierEntry modifier, float radius) {
        return radius;
    }

    default void onChordRelease(IToolStackView tool, ModifierEntry modifier,
                                LivingEntity player, ChordDescriptor chord,
                                @Nullable LivingEntity center) {
    }

    default void onChainFinisher(IToolStackView tool, ModifierEntry modifier,
                                 LivingEntity player, LivingEntity target, ChordDescriptor chord) {
    }

    record AllMerger(Collection<ChainModifierHook> modules) implements ChainModifierHook {
        @Override
        public float modifyConcertoGain(IToolStackView tool, ModifierEntry modifier,
                                        Element element, ElementActionType actionType, float concerto) {
            for (ChainModifierHook module : modules) {
                concerto = module.modifyConcertoGain(tool, modifier, element, actionType, concerto);
            }
            return concerto;
        }

        @Override
        public float modifyChordDamage(IToolStackView tool, ModifierEntry modifier,
                                       ChordDescriptor chord, float damage) {
            for (ChainModifierHook module : modules) {
                damage = module.modifyChordDamage(tool, modifier, chord, damage);
            }
            return damage;
        }

        @Override
        public float modifyChordRadius(IToolStackView tool, ModifierEntry modifier,
                                       ChordDescriptor chord, float radius) {
            for (ChainModifierHook module : modules) {
                radius = module.modifyChordRadius(tool, modifier, chord, radius);
            }
            return radius;
        }

        @Override
        public int modifyChordCooldown(IToolStackView tool, ModifierEntry modifier, int cooldown) {
            for (ChainModifierHook module : modules) {
                cooldown = module.modifyChordCooldown(tool, modifier, cooldown);
            }
            return cooldown;
        }

        @Override
        public int modifyFinaleBuffDuration(IToolStackView tool, ModifierEntry modifier, int duration) {
            for (ChainModifierHook module : modules) {
                duration = module.modifyFinaleBuffDuration(tool, modifier, duration);
            }
            return duration;
        }

        @Override
        public float modifyFinisherDamage(IToolStackView tool, ModifierEntry modifier, float damage) {
            for (ChainModifierHook module : modules) {
                damage = module.modifyFinisherDamage(tool, modifier, damage);
            }
            return damage;
        }

        @Override
        public float modifyFinisherRadius(IToolStackView tool, ModifierEntry modifier, float radius) {
            for (ChainModifierHook module : modules) {
                radius = module.modifyFinisherRadius(tool, modifier, radius);
            }
            return radius;
        }

        @Override
        public void onChordRelease(IToolStackView tool, ModifierEntry modifier,
                                   LivingEntity player, ChordDescriptor chord,
                                   @Nullable LivingEntity center) {
            for (ChainModifierHook module : modules) {
                module.onChordRelease(tool, modifier, player, chord, center);
            }
        }

        @Override
        public void onChainFinisher(IToolStackView tool, ModifierEntry modifier,
                                    LivingEntity player, LivingEntity target, ChordDescriptor chord) {
            for (ChainModifierHook module : modules) {
                module.onChainFinisher(tool, modifier, player, target, chord);
            }
        }
    }
}
