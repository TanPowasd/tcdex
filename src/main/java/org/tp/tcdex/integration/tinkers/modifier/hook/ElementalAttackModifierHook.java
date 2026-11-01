package org.tp.tcdex.integration.tinkers.modifier.hook;

import org.tp.tcdex.api.element.Element;
import slimeknights.tconstruct.library.modifiers.ModifierEntry;
import slimeknights.tconstruct.library.tools.nbt.IToolStackView;

import java.util.Collection;

/**
 * 元素攻击 Hook：词条调整元素伤害与怪物元素护盾破盾效率。
 */
public interface ElementalAttackModifierHook {

    default float modifyElementalDamage(IToolStackView tool, ModifierEntry modifier, Element element, float amount) {
        return amount;
    }

    default float modifyShieldEfficiency(IToolStackView tool, ModifierEntry modifier, Element shieldElement, float efficiency) {
        return efficiency;
    }

    record AllMerger(Collection<ElementalAttackModifierHook> modules) implements ElementalAttackModifierHook {
        @Override
        public float modifyElementalDamage(IToolStackView tool, ModifierEntry modifier, Element element, float amount) {
            for (ElementalAttackModifierHook module : modules) {
                amount = module.modifyElementalDamage(tool, modifier, element, amount);
            }
            return amount;
        }

        @Override
        public float modifyShieldEfficiency(IToolStackView tool, ModifierEntry modifier, Element shieldElement, float efficiency) {
            for (ElementalAttackModifierHook module : modules) {
                efficiency = module.modifyShieldEfficiency(tool, modifier, shieldElement, efficiency);
            }
            return efficiency;
        }
    }
}
