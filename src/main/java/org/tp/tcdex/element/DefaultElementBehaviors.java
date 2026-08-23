package org.tp.tcdex.element;

import net.minecraft.core.particles.ParticleTypes;
import net.minecraft.core.BlockPos;
import net.minecraft.server.level.ServerLevel;
import net.minecraft.world.effect.MobEffectInstance;
import net.minecraft.world.effect.MobEffects;
import net.minecraft.world.entity.LivingEntity;
import net.minecraft.world.entity.player.Player;
import net.minecraft.world.level.Level;
import net.minecraft.world.phys.AABB;
import net.minecraft.world.phys.Vec3;
import org.tp.tcdex.modifier.elemental.IElementalEntity;

import java.util.List;

/**
 * 内置元素默认行为。
 *
 * <p>阶段 2：把部分散落的硬编码环境效果收敛到 ElementBehavior，
 * 便于以后由自定义元素覆盖。</p>
 */
public final class DefaultElementBehaviors {

    private DefaultElementBehaviors() {
    }

    public static void registerAll() {
        registerSolar();
        registerStasis();
        registerTide();
        registerVoid();
        registerArc();
        registerMistflow();
    }

    private static void registerSolar() {
        ElementBehaviorRegistry.register(Elements.SOLAR, new ElementBehavior() {
            @Override
            public void onEnvironment(ServerLevel level, BlockPos pos, Element element) {
                for (LivingEntity target : nearby(level, pos)) {
                    target.setSecondsOnFire(2);
                }
            }
        });
    }

    private static void registerStasis() {
        ElementBehaviorRegistry.register(Elements.STASIS, new ElementBehavior() {
            @Override
            public void onEnvironment(ServerLevel level, BlockPos pos, Element element) {
                for (LivingEntity target : nearby(level, pos)) {
                    target.addEffect(new MobEffectInstance(MobEffects.MOVEMENT_SLOWDOWN, 40, 1, false, true));
                }
            }
        });
    }

    private static void registerTide() {
        ElementBehaviorRegistry.register(Elements.TIDE, new ElementBehavior() {
            @Override
            public void onEnvironment(ServerLevel level, BlockPos pos, Element element) {
                for (LivingEntity target : nearby(level, pos)) {
                    IElementalEntity.of(target).addElementState(Elements.TIDE, 1, 60);
                }
            }
        });
    }

    private static void registerVoid() {
        ElementBehaviorRegistry.register(Elements.VOID, new ElementBehavior() {
            @Override
            public void onEnvironment(ServerLevel level, BlockPos pos, Element element) {
                for (LivingEntity target : nearby(level, pos)) {
                    target.addEffect(new MobEffectInstance(MobEffects.WEAKNESS, 40, 0, false, true));
                }
            }
        });
    }

    private static void registerArc() {
        ElementBehaviorRegistry.register(Elements.ARC, new ElementBehavior() {
            @Override
            public void onEnvironment(ServerLevel level, BlockPos pos, Element element) {
                for (LivingEntity target : nearby(level, pos)) {
                    IElementalEntity.of(target).addElementState(Elements.ARC, 1, 60);
                    level.sendParticles(ParticleTypes.ELECTRIC_SPARK,
                            target.getX(), target.getY() + 1.0, target.getZ(),
                            4, 0.2, 0.2, 0.2, 0.01);
                }
            }
        });
    }

    private static void registerMistflow() {
        ElementBehaviorRegistry.register(Elements.MISTFLOW, new ElementBehavior() {
            @Override
            public void onEnvironment(ServerLevel level, BlockPos pos, Element element) {
                Vec3 center = new Vec3(pos.getX(), pos.getY(), pos.getZ());
                for (LivingEntity target : nearby(level, pos)) {
                    Vec3 dir = center.subtract(target.position());
                    if (dir.lengthSqr() > 0.001) {
                        target.setDeltaMovement(target.getDeltaMovement().add(dir.normalize().scale(-0.1)));
                    }
                }
            }
        });
    }

    private static List<LivingEntity> nearby(ServerLevel level, BlockPos pos) {
        return level.getEntitiesOfClass(LivingEntity.class, new AABB(pos).inflate(2.0),
                e -> e.isAlive() && !(e instanceof Player));
    }
}
