package org.tp.tcdex.integration.tinkers.modifier.hook;

import net.minecraft.world.entity.LivingEntity;
import net.minecraftforge.event.entity.living.LivingDeathEvent;
import slimeknights.tconstruct.library.tools.nbt.IToolStackView;

import java.util.Collection;

/**
 * 匠魂工具击杀生物 Hook（由 {@code TinkersToolBridge#onLivingDeath} 统一派发）。
 */
public interface KillingHook {

    default void onKillLivingTarget(IToolStackView tool, LivingDeathEvent event,
                                    LivingEntity attacker, LivingEntity target, int level) {
    }

    record AllMerger(Collection<KillingHook> modules) implements KillingHook {
        @Override
        public void onKillLivingTarget(IToolStackView tool, LivingDeathEvent event,
                                       LivingEntity attacker, LivingEntity target, int level) {
            for (KillingHook module : modules) {
                module.onKillLivingTarget(tool, event, attacker, target, level);
            }
        }
    }
}
