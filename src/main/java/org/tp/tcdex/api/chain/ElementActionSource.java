package org.tp.tcdex.api.chain;

import net.minecraft.world.entity.LivingEntity;
import net.minecraft.world.entity.player.Player;
import net.minecraft.world.item.ItemStack;
import org.tp.tcdex.api.element.Element;

import javax.annotation.Nullable;

/**
 * 自定义元素行为来源扩展接口：附属 Mod 注册后，对应物品/技能在造成元素伤害时自动计入原命连携链。
 */
public interface ElementActionSource {

    boolean matches(Player player, ItemStack stack, @Nullable LivingEntity target, Element element);

    ElementActionType actionType();

    @Nullable
    default ElementActionType resolve(Player player, ItemStack stack, @Nullable LivingEntity target, Element element) {
        return matches(player, stack, target, element) ? actionType() : null;
    }
}
