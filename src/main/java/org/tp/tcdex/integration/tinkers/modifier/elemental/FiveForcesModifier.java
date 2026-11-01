package org.tp.tcdex.integration.tinkers.modifier.elemental;

import net.minecraft.network.chat.Component;
import net.minecraft.server.level.ServerLevel;
import net.minecraft.world.entity.LivingEntity;
import net.minecraft.world.entity.player.Player;
import org.tp.tcdex.api.element.Element;
import org.tp.tcdex.core.TcdexConstants;
import org.tp.tcdex.domain.progression.TranscendenceService;
import org.tp.tcdex.integration.tinkers.modifier.ModifierExclusivity;
import org.tp.tcdex.integration.tinkers.modifier.base.TcdexBaseModifier;
import org.tp.tcdex.integration.tinkers.modifier.hook.TcdexHooks;
import org.tp.tcdex.state.entity.ElementalEntityAccess;
import slimeknights.tconstruct.library.modifiers.ModifierEntry;
import slimeknights.tconstruct.library.modifiers.ModifierId;
import slimeknights.tconstruct.library.modifiers.ModifierManager;
import slimeknights.tconstruct.library.tools.nbt.IToolStackView;
import slimeknights.tconstruct.library.tools.nbt.ToolStack;

import javax.annotation.Nullable;

/**
 * 五项之力 (five_forces)：每次攻击将动能伤害随机化为一种可充能元素伤害并施加同源状态。
 */
public class FiveForcesModifier extends TcdexBaseModifier {

    public static void registerModifier(ModifierManager.ModifierRegistrationEvent event) {
        event.registerStatic(new ModifierId(TcdexConstants.MODID, "five_forces"), new FiveForcesModifier());
    }

    @Override
    public Component getDisplayName(int level) {
        return super.getDisplayName();
    }

    @Override
    protected Component modifierValidate(IToolStackView tool, ModifierEntry modifier) {
        return ModifierExclusivity.validate(tool, modifier);
    }

    public static void applyHitState(@Nullable ToolStack tool, @Nullable LivingEntity attacker,
                                     LivingEntity target, Element element) {
        if (element == null || target.level().isClientSide) {
            return;
        }
        if (target.level() instanceof ServerLevel serverLevel) {
            serverLevel.sendParticles(element.particle(),
                    target.getX(), target.getY() + 1.0, target.getZ(),
                    15, 0.3, 0.3, 0.3, 0.1);
        }
        float stacks = element.stacksPerHit();
        int duration = element.stateDuration();
        if (tool != null) {
            for (ModifierEntry entry : tool.getModifierList()) {
                stacks = entry.getHook(TcdexHooks.ELEMENTAL_STATE_APPLY)
                        .modifyStateStacks(tool, entry, element, stacks);
                duration = entry.getHook(TcdexHooks.ELEMENTAL_STATE_APPLY)
                        .modifyStateDuration(tool, entry, element, duration);
            }
        }
        if (attacker instanceof Player player) {
            stacks = TranscendenceService.applyStateMultiplier(player, stacks);
        }
        if (stacks > 0.0f && duration > 0) {
            ElementalEntityAccess.of(target).addElementState(element, stacks, duration);
        }
    }
}
