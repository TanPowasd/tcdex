package org.tp.tcdex.integration.tinkers.modifier.melee;

import net.minecraft.network.chat.Component;
import net.minecraft.network.chat.TextColor;
import net.minecraft.world.entity.player.Player;
import net.minecraft.world.item.TooltipFlag;
import org.tp.tcdex.api.element.Element;
import org.tp.tcdex.api.element.Elements;
import org.tp.tcdex.core.TcdexConstants;
import org.tp.tcdex.integration.tinkers.modifier.ModifierHelper;
import org.tp.tcdex.integration.tinkers.modifier.base.TcdexBaseModifier;
import slimeknights.mantle.client.TooltipKey;
import slimeknights.tconstruct.library.modifiers.ModifierEntry;
import slimeknights.tconstruct.library.modifiers.ModifierId;
import slimeknights.tconstruct.library.modifiers.ModifierManager;
import slimeknights.tconstruct.library.tools.nbt.IToolStackView;

import javax.annotation.Nullable;
import java.util.List;

/**
 * 电弧增幅 (arc_amplifier)：前置需要元素充能（电弧），增强电弧 Jolt 连锁伤害 ×1.5、连锁半径 +1 格。
 */
public class ArcAmplifierModifier extends TcdexBaseModifier {

    private static final float DAMAGE_BONUS = 1.5f;
    private static final float RADIUS_BONUS = 1.0f;

    public static void registerModifier(ModifierManager.ModifierRegistrationEvent event) {
        event.registerStatic(new ModifierId(TcdexConstants.MODID, "arc_amplifier"), new ArcAmplifierModifier());
    }

    @Override
    public Component getDisplayName(int level) {
        return super.getDisplayName();
    }

    @Override
    protected Component modifierValidate(IToolStackView tool, ModifierEntry modifier) {
        if (!ModifierHelper.hasElementalCharge(tool, Elements.ARC)) {
            return Component.translatable("modifier.tcdex.requires.elemental_arc");
        }
        return null;
    }

    @Override
    protected void modifierAddTooltip(IToolStackView tool, ModifierEntry modifier, @Nullable Player player,
                                      List<Component> tooltip, TooltipKey tooltipKey, TooltipFlag tooltipFlag) {
        if (!ModifierHelper.hasElementalCharge(tool, Elements.ARC)) {
            tooltip.add(Component.translatable("modifier.tcdex.requires.elemental_arc")
                    .withStyle(style -> style.withColor(TextColor.fromRgb(0xFFFF5555))));
        }
    }

    @Override
    protected float modifierModifyKeywordDamage(IToolStackView tool, ModifierEntry modifier, Element keyword, float damage) {
        if (Elements.ARC.equals(keyword) && ModifierHelper.hasElementalCharge(tool, Elements.ARC)) {
            return damage * DAMAGE_BONUS;
        }
        return damage;
    }

    @Override
    protected float modifierModifyKeywordRadius(IToolStackView tool, ModifierEntry modifier, Element keyword, float radius) {
        if (Elements.ARC.equals(keyword) && ModifierHelper.hasElementalCharge(tool, Elements.ARC)) {
            return radius + RADIUS_BONUS;
        }
        return radius;
    }
}
