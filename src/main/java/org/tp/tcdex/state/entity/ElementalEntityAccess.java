package org.tp.tcdex.state.entity;

import net.minecraft.world.entity.LivingEntity;

/**
 * 由极薄 Mixin 注入到 {@link LivingEntity} 的访问桥接接口。
 */
public interface ElementalEntityAccess {

    EntityElementalComponent tcdex$elemental();

    static EntityElementalComponent of(LivingEntity entity) {
        return ((ElementalEntityAccess) entity).tcdex$elemental();
    }
}
