package org.tp.tcdex.integration.tinkers.modifier.hook;

import net.minecraft.world.entity.LivingEntity;
import org.tp.tcdex.api.element.Element;
import slimeknights.tconstruct.library.modifiers.ModifierEntry;
import slimeknights.tconstruct.library.tools.nbt.IToolStackView;

import javax.annotation.Nullable;
import java.util.Collection;

/**
 * 怪物护盾击破 Hook：调整破盾爆炸伤害或触发破盾联动。
 */
public interface ShieldBreakHook {

    default float modifyBreakExplosion(IToolStackView tool, ModifierEntry modifier,
                                       LivingEntity target, Element shieldElement, float damage) {
        return damage;
    }

    default void onShieldBreak(IToolStackView tool, ModifierEntry modifier,
                               LivingEntity target, Element shieldElement, @Nullable LivingEntity attacker) {
    }

    record AllMerger(Collection<ShieldBreakHook> modules) implements ShieldBreakHook {
        @Override
        public float modifyBreakExplosion(IToolStackView tool, ModifierEntry modifier,
                                          LivingEntity target, Element shieldElement, float damage) {
            for (ShieldBreakHook module : modules) {
                damage = module.modifyBreakExplosion(tool, modifier, target, shieldElement, damage);
            }
            return damage;
        }

        @Override
        public void onShieldBreak(IToolStackView tool, ModifierEntry modifier,
                                  LivingEntity target, Element shieldElement, @Nullable LivingEntity attacker) {
            for (ShieldBreakHook module : modules) {
                module.onShieldBreak(tool, modifier, target, shieldElement, attacker);
            }
        }
    }
}
