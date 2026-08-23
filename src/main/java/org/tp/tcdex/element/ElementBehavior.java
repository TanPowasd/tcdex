package org.tp.tcdex.element;

import net.minecraft.core.BlockPos;
import net.minecraft.server.level.ServerLevel;
import net.minecraft.world.entity.LivingEntity;

import javax.annotation.Nullable;

/**
 * 元素行为扩展接口。
 *
 * <p>每个元素可以注册一个行为包，负责该元素在战斗与环境中触发的特殊逻辑。</p>
 */
public interface ElementBehavior {

    /** 元素状态被施加到目标身上时调用 */
    default void onApply(LivingEntity target, Element element, float stacks, int duration) {
    }

    /** 元素状态在目标身上每 tick 结算时调用（服务端） */
    default void onTick(LivingEntity entity, Element element, float stacks, int duration) {
    }

    /** 目标受到攻击时调用，用于关键词结算 */
    default void onHurt(LivingEntity target, Element element, float damage,
                        @Nullable LivingEntity attacker) {
    }

    /** 持有该元素状态的攻击者击杀目标时调用 */
    default void onKill(LivingEntity attacker, LivingEntity target, Element element) {
    }

    /** 元素在环境中留下痕迹时调用（服务端） */
    default void onEnvironment(ServerLevel level, BlockPos pos, Element element) {
    }
}
