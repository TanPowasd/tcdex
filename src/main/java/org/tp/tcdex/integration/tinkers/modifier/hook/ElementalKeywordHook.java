package org.tp.tcdex.integration.tinkers.modifier.hook;

import org.tp.tcdex.api.element.Element;
import slimeknights.tconstruct.library.modifiers.ModifierEntry;
import slimeknights.tconstruct.library.tools.nbt.IToolStackView;

import java.util.Collection;

/**
 * 元素关键词结算 Hook：词条调整 Sever/Shatter/Weaken/Volatile/Jolt/Refract 的倍率、伤害与范围。
 */
public interface ElementalKeywordHook {

    default float modifyKeywordMultiplier(IToolStackView tool, ModifierEntry modifier, Element keyword, float multiplier) {
        return multiplier;
    }

    default float modifyKeywordDamage(IToolStackView tool, ModifierEntry modifier, Element keyword, float damage) {
        return damage;
    }

    default float modifyKeywordRadius(IToolStackView tool, ModifierEntry modifier, Element keyword, float radius) {
        return radius;
    }

    record AllMerger(Collection<ElementalKeywordHook> modules) implements ElementalKeywordHook {
        @Override
        public float modifyKeywordMultiplier(IToolStackView tool, ModifierEntry modifier, Element keyword, float multiplier) {
            for (ElementalKeywordHook module : modules) {
                multiplier = module.modifyKeywordMultiplier(tool, modifier, keyword, multiplier);
            }
            return multiplier;
        }

        @Override
        public float modifyKeywordDamage(IToolStackView tool, ModifierEntry modifier, Element keyword, float damage) {
            for (ElementalKeywordHook module : modules) {
                damage = module.modifyKeywordDamage(tool, modifier, keyword, damage);
            }
            return damage;
        }

        @Override
        public float modifyKeywordRadius(IToolStackView tool, ModifierEntry modifier, Element keyword, float radius) {
            for (ElementalKeywordHook module : modules) {
                radius = module.modifyKeywordRadius(tool, modifier, keyword, radius);
            }
            return radius;
        }
    }
}
