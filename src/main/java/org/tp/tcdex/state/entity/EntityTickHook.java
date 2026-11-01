package org.tp.tcdex.state.entity;

import net.minecraft.world.entity.LivingEntity;

import java.util.function.BiConsumer;

/**
 * 供极薄 Mixin 调用的实体每 tick 委托钩子。
 *
 * <p>使 {@code mixin} 层与 {@code combat} 编排层完全解耦，由 {@code CombatPipelineOrchestrator}
 * 启动时注入实际处理器。</p>
 */
public final class EntityTickHook {

    private static volatile BiConsumer<LivingEntity, EntityElementalComponent> delegate = (entity, comp) -> {};

    private EntityTickHook() {
    }

    public static void register(BiConsumer<LivingEntity, EntityElementalComponent> handler) {
        delegate = handler != null ? handler : (entity, comp) -> {};
    }

    public static void onLivingTick(LivingEntity entity, EntityElementalComponent component) {
        delegate.accept(entity, component);
    }
}
