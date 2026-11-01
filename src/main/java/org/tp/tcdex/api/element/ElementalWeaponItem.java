package org.tp.tcdex.api.element;

import net.minecraft.world.item.ItemStack;

import javax.annotation.Nullable;

/**
 * 非匠魂自定义元素武器接口：附属 Mod 物品实现本接口即可接入 TCDEX 攻击元素判定。
 */
public interface ElementalWeaponItem {

    @Nullable
    Element getElement(ItemStack stack);
}
