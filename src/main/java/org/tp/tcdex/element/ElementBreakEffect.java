package org.tp.tcdex.element;

import net.minecraft.world.entity.LivingEntity;
import net.minecraft.world.level.Level;

/**
 * 破绽类型效果：进入破绽与破绽持续 tick 的行为。
 */
public interface ElementBreakEffect {

    /** 进入破绽时触发（一次性演出/伤害） */
    default void onBreakEnter(Level level, LivingEntity self, Element source) {
    }

    /** 破绽窗口内周期性触发（服务端，通常每秒一次） */
    default void onBreakTick(Level level, LivingEntity self, Element source) {
    }
}
