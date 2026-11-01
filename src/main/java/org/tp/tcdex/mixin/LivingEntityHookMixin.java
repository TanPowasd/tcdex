package org.tp.tcdex.mixin;

import net.minecraft.nbt.CompoundTag;
import net.minecraft.world.entity.LivingEntity;
import org.spongepowered.asm.mixin.Mixin;
import org.spongepowered.asm.mixin.Unique;
import org.spongepowered.asm.mixin.injection.At;
import org.spongepowered.asm.mixin.injection.Inject;
import org.spongepowered.asm.mixin.injection.callback.CallbackInfo;
import org.tp.tcdex.state.entity.ElementalEntityAccess;
import org.tp.tcdex.state.entity.EntityElementalComponent;
import org.tp.tcdex.state.entity.EntityTickHook;

/**
 * 极薄实体状态与生命周期委托 Mixin（零业务逻辑）。
 */
@Mixin(LivingEntity.class)
public abstract class LivingEntityHookMixin implements ElementalEntityAccess {

    @Unique
    private final EntityElementalComponent tcdex$component =
            new EntityElementalComponent((LivingEntity) (Object) this);

    @Override
    public EntityElementalComponent tcdex$elemental() {
        return tcdex$component;
    }

    @Inject(method = "tick", at = @At("TAIL"))
    private void tcdex$onTickTail(CallbackInfo ci) {
        EntityTickHook.onLivingTick((LivingEntity) (Object) this, tcdex$component);
    }

    @Inject(method = "addAdditionalSaveData", at = @At("TAIL"))
    private void tcdex$onSave(CompoundTag compound, CallbackInfo ci) {
        tcdex$component.save(compound);
    }

    @Inject(method = "readAdditionalSaveData", at = @At("TAIL"))
    private void tcdex$onLoad(CompoundTag compound, CallbackInfo ci) {
        tcdex$component.load(compound);
    }
}
