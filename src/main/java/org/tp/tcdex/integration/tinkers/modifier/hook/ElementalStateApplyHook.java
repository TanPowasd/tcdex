package org.tp.tcdex.integration.tinkers.modifier.hook;

import org.tp.tcdex.api.element.Element;
import slimeknights.tconstruct.library.modifiers.ModifierEntry;
import slimeknights.tconstruct.library.tools.nbt.IToolStackView;

import java.util.Collection;

/**
 * 元素状态施加 Hook：武器命中施加元素状态时调整层数与时长。
 */
public interface ElementalStateApplyHook {

    default float modifyStateStacks(IToolStackView tool, ModifierEntry modifier,
                                    Element element, float stacks) {
        return stacks;
    }

    default int modifyStateDuration(IToolStackView tool, ModifierEntry modifier,
                                    Element element, int duration) {
        return duration;
    }

    record AllMerger(Collection<ElementalStateApplyHook> modules) implements ElementalStateApplyHook {
        @Override
        public float modifyStateStacks(IToolStackView tool, ModifierEntry modifier,
                                       Element element, float stacks) {
            for (ElementalStateApplyHook module : modules) {
                stacks = module.modifyStateStacks(tool, modifier, element, stacks);
            }
            return stacks;
        }

        @Override
        public int modifyStateDuration(IToolStackView tool, ModifierEntry modifier,
                                       Element element, int duration) {
            for (ElementalStateApplyHook module : modules) {
                duration = module.modifyStateDuration(tool, modifier, element, duration);
            }
            return duration;
        }
    }
}
