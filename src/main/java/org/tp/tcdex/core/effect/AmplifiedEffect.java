package org.tp.tcdex.core.effect;

import net.minecraft.world.effect.MobEffect;
import net.minecraft.world.effect.MobEffectCategory;
import net.minecraft.world.entity.ai.attributes.AttributeModifier;
import net.minecraft.world.entity.ai.attributes.Attributes;
import net.minecraftforge.common.ForgeMod;

import java.util.UUID;

/**
 * 增幅（Amplified）：击杀带电弧标记目标获得，+10% 移速、-10% 重力，死亡触发电弧爆发。
 */
public class AmplifiedEffect extends MobEffect {

    public static final int DURATION = 200;
    public static final float BURST_RADIUS = 3.0f;
    public static final float BURST_DAMAGE = 4.0f;

    private static final UUID SPEED_UUID = UUID.fromString("9c2f1b4e-7a3d-4f6b-8c1e-5d9a2b4c6f10");
    private static final UUID GRAVITY_UUID = UUID.fromString("1d4e7a9c-3b5f-4c8e-9a2d-6f1b3c5e7a90");

    public AmplifiedEffect() {
        super(MobEffectCategory.BENEFICIAL, 0x5CC8FF);
        addAttributeModifier(Attributes.MOVEMENT_SPEED, SPEED_UUID.toString(), 0.1, AttributeModifier.Operation.MULTIPLY_TOTAL);
        addAttributeModifier(ForgeMod.ENTITY_GRAVITY.get(), GRAVITY_UUID.toString(), -0.1, AttributeModifier.Operation.MULTIPLY_TOTAL);
    }
}
