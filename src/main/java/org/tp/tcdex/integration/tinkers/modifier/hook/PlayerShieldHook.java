package org.tp.tcdex.integration.tinkers.modifier.hook;

import net.minecraft.world.entity.player.Player;
import slimeknights.tconstruct.library.modifiers.ModifierEntry;
import slimeknights.tconstruct.library.tools.nbt.IToolStackView;

import java.util.Collection;

/**
 * 玩家外层护盾吸收与脱战回复速率 Hook。
 */
public interface PlayerShieldHook {

    default float modifyAbsorbed(IToolStackView tool, ModifierEntry modifier,
                                 Player player, float damageAmount, float absorbed) {
        return absorbed;
    }

    default float modifyRegenRate(IToolStackView tool, ModifierEntry modifier,
                                  Player player, float rate) {
        return rate;
    }

    record AllMerger(Collection<PlayerShieldHook> modules) implements PlayerShieldHook {
        @Override
        public float modifyAbsorbed(IToolStackView tool, ModifierEntry modifier,
                                    Player player, float damageAmount, float absorbed) {
            for (PlayerShieldHook module : modules) {
                absorbed = module.modifyAbsorbed(tool, modifier, player, damageAmount, absorbed);
            }
            return absorbed;
        }

        @Override
        public float modifyRegenRate(IToolStackView tool, ModifierEntry modifier,
                                     Player player, float rate) {
            for (PlayerShieldHook module : modules) {
                rate = module.modifyRegenRate(tool, modifier, player, rate);
            }
            return rate;
        }
    }
}
