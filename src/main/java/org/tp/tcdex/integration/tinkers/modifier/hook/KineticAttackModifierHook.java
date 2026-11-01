package org.tp.tcdex.integration.tinkers.modifier.hook;

import net.minecraft.world.entity.LivingEntity;
import org.tp.tcdex.api.element.Element;
import org.tp.tcdex.integration.tinkers.modifier.elemental.ElementalModifier;
import slimeknights.tconstruct.library.modifiers.ModifierEntry;
import slimeknights.tconstruct.library.tools.nbt.IToolStackView;

import java.util.Collection;

/**
 * 动能攻击 Hook：动能武器词条调整动能伤害与动能破盾效率。
 */
public interface KineticAttackModifierHook {

    default float modifyKineticDamage(IToolStackView tool, ModifierEntry modifier, LivingEntity target, float amount) {
        return amount;
    }

    default float modifyKineticShieldEfficiency(IToolStackView tool, ModifierEntry modifier, Element shieldElement, float efficiency) {
        return efficiency;
    }

    static boolean isKineticTool(IToolStackView tool) {
        return tool != null && tool.getPersistentData().getString(ElementalModifier.ELEMENT_KEY).isEmpty();
    }

    record AllMerger(Collection<KineticAttackModifierHook> modules) implements KineticAttackModifierHook {
        @Override
        public float modifyKineticDamage(IToolStackView tool, ModifierEntry modifier, LivingEntity target, float amount) {
            for (KineticAttackModifierHook module : modules) {
                amount = module.modifyKineticDamage(tool, modifier, target, amount);
            }
            return amount;
        }

        @Override
        public float modifyKineticShieldEfficiency(IToolStackView tool, ModifierEntry modifier, Element shieldElement, float efficiency) {
            for (KineticAttackModifierHook module : modules) {
                efficiency = module.modifyKineticShieldEfficiency(tool, modifier, shieldElement, efficiency);
            }
            return efficiency;
        }
    }
}
