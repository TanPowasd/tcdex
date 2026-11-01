package org.tp.tcdex.integration.tinkers.modifier.special;

import net.minecraft.network.chat.Component;
import net.minecraft.world.entity.player.Player;
import net.minecraft.world.item.TooltipFlag;
import org.tp.tcdex.core.TcdexConstants;
import org.tp.tcdex.integration.tinkers.modifier.base.TcdexBaseModifier;
import slimeknights.mantle.client.TooltipKey;
import slimeknights.tconstruct.library.modifiers.ModifierEntry;
import slimeknights.tconstruct.library.modifiers.ModifierId;
import slimeknights.tconstruct.library.modifiers.ModifierManager;
import slimeknights.tconstruct.library.tools.nbt.IToolStackView;

import javax.annotation.Nullable;
import java.util.List;

/**
 * 元素精通 (elemental_mastery)：每级提供 20 点全局元素精通。
 */
public class ElementalMasteryModifier extends TcdexBaseModifier {

    public static final int MASTERY_PER_LEVEL = 20;

    public static void registerModifier(ModifierManager.ModifierRegistrationEvent event) {
        event.registerStatic(new ModifierId(TcdexConstants.MODID, "elemental_mastery"), new ElementalMasteryModifier());
    }

    @Override
    public Component getDisplayName(int level) {
        return super.getDisplayName();
    }

    @Override
    protected void modifierAddTooltip(IToolStackView tool, ModifierEntry modifier, @Nullable Player player,
                                      List<Component> tooltip, TooltipKey tooltipKey, TooltipFlag tooltipFlag) {
        tooltip.add(Component.translatable("modifier.tcdex.elemental_mastery.tooltip",
                MASTERY_PER_LEVEL * modifier.getLevel()));
    }
}
