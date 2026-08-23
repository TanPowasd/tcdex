package org.tp.tcdex.element;

import net.minecraft.world.entity.LivingEntity;
import net.minecraft.world.entity.player.Player;
import net.minecraft.world.level.Level;

import java.util.List;

/**
 * 元素爆发效果接口。
 */
public interface ElementBurstEffect {

    void execute(Level level, Player player, List<LivingEntity> targets, Element element);
}
