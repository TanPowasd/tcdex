package org.tp.tcdex.integration.tinkers.modifier.hook;

import net.minecraft.world.damagesource.DamageSource;
import net.minecraft.world.entity.player.Player;
import slimeknights.tconstruct.library.modifiers.ModifierEntry;
import slimeknights.tconstruct.library.tools.nbt.IToolStackView;

import java.util.Collection;

/**
 * 玩家外层护盾破碎 Hook：减免溢出伤害并触发破碎联动。
 */
public interface PlayerShieldBreakHook {

    default float modifyBreakOverflow(IToolStackView tool, ModifierEntry modifier,
                                      Player player, DamageSource source, float overflow) {
        return overflow;
    }

    default void onShieldBreak(IToolStackView tool, ModifierEntry modifier,
                               Player player, DamageSource source, float overflow) {
    }

    record AllMerger(Collection<PlayerShieldBreakHook> modules) implements PlayerShieldBreakHook {
        @Override
        public float modifyBreakOverflow(IToolStackView tool, ModifierEntry modifier,
                                         Player player, DamageSource source, float overflow) {
            for (PlayerShieldBreakHook module : modules) {
                overflow = module.modifyBreakOverflow(tool, modifier, player, source, overflow);
            }
            return overflow;
        }

        @Override
        public void onShieldBreak(IToolStackView tool, ModifierEntry modifier,
                                  Player player, DamageSource source, float overflow) {
            for (PlayerShieldBreakHook module : modules) {
                module.onShieldBreak(tool, modifier, player, source, overflow);
            }
        }
    }
}
