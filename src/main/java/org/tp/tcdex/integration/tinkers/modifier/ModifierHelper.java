package org.tp.tcdex.integration.tinkers.modifier;

import org.tp.tcdex.api.element.Element;
import org.tp.tcdex.integration.tinkers.modifier.elemental.ElementalModifier;
import slimeknights.tconstruct.library.modifiers.Modifier;
import slimeknights.tconstruct.library.modifiers.ModifierEntry;
import slimeknights.tconstruct.library.modifiers.ModifierId;
import slimeknights.tconstruct.library.tools.nbt.IToolStackView;

import javax.annotation.Nullable;

/**
 * 匠魂词条前置依赖检查辅助器。
 */
public final class ModifierHelper {

    private ModifierHelper() {
    }

    public static boolean hasModifier(IToolStackView tool, Class<? extends Modifier> type) {
        if (tool == null || type == null) {
            return false;
        }
        for (ModifierEntry entry : tool.getModifierList()) {
            if (type.isInstance(entry.getModifier())) {
                return true;
            }
        }
        return false;
    }

    public static boolean hasModifier(IToolStackView tool, ModifierId id) {
        if (tool == null || id == null) {
            return false;
        }
        for (ModifierEntry entry : tool.getModifierList()) {
            if (id.equals(entry.getId())) {
                return true;
            }
        }
        return false;
    }

    public static boolean hasElementalCharge(IToolStackView tool) {
        return hasModifier(tool, ElementalModifier.class);
    }

    @Nullable
    public static Element getElementalChargeElement(IToolStackView tool) {
        if (tool == null) {
            return null;
        }
        return ElementalModifier.parseElement(tool.getPersistentData().getString(ElementalModifier.ELEMENT_KEY));
    }

    public static boolean hasElementalCharge(IToolStackView tool, Element element) {
        return hasElementalCharge(tool) && element != null && element.equals(getElementalChargeElement(tool));
    }
}
