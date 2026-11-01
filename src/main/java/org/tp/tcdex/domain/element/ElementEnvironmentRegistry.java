package org.tp.tcdex.domain.element;

import net.minecraft.core.BlockPos;
import net.minecraft.core.particles.ParticleTypes;
import net.minecraft.server.level.ServerLevel;
import net.minecraft.world.effect.MobEffectInstance;
import net.minecraft.world.effect.MobEffects;
import net.minecraft.world.entity.LivingEntity;
import net.minecraft.world.entity.player.Player;
import net.minecraft.world.phys.AABB;
import net.minecraft.world.phys.Vec3;
import org.tp.tcdex.api.element.Element;
import org.tp.tcdex.api.element.Elements;
import org.tp.tcdex.state.entity.ElementalEntityAccess;
import org.tp.tcdex.state.world.LevelCombatCapability;
import org.tp.tcdex.state.world.LevelCombatWorld;

import java.util.Iterator;
import java.util.List;
import java.util.Map;
import java.util.concurrent.ConcurrentHashMap;

/**
 * 元素环境行为注册表与元素痕迹（挂载于 {@link LevelCombatWorld}）结算服务。
 */
public final class ElementEnvironmentRegistry {

    public static final int DEFAULT_TRACE_DURATION = 100;
    private static final int TRACE_INTERVAL = 10;

    @FunctionalInterface
    public interface EnvironmentHandler {
        void onEnvironment(ServerLevel level, BlockPos pos, Element element);
    }

    private static final EnvironmentHandler NOOP = (level, pos, element) -> {};
    private static final Map<Element, EnvironmentHandler> HANDLERS = new ConcurrentHashMap<>();

    static {
        register(Elements.SOLAR, (level, pos, el) -> {
            for (LivingEntity target : nearbyTargets(level, pos)) {
                target.setSecondsOnFire(2);
            }
        });
        register(Elements.STASIS, (level, pos, el) -> {
            for (LivingEntity target : nearbyTargets(level, pos)) {
                target.addEffect(new MobEffectInstance(MobEffects.MOVEMENT_SLOWDOWN, 40, 1, false, true));
            }
        });
        register(Elements.TIDE, (level, pos, el) -> {
            for (LivingEntity target : nearbyTargets(level, pos)) {
                ElementalEntityAccess.of(target).addElementState(Elements.TIDE, 1.0f, 60);
            }
        });
        register(Elements.VOID, (level, pos, el) -> {
            for (LivingEntity target : nearbyTargets(level, pos)) {
                target.addEffect(new MobEffectInstance(MobEffects.WEAKNESS, 40, 0, false, true));
            }
        });
        register(Elements.ARC, (level, pos, el) -> {
            for (LivingEntity target : nearbyTargets(level, pos)) {
                ElementalEntityAccess.of(target).addElementState(Elements.ARC, 1.0f, 60);
                level.sendParticles(ParticleTypes.ELECTRIC_SPARK,
                        target.getX(), target.getY() + 1.0, target.getZ(), 4, 0.2, 0.2, 0.2, 0.01);
            }
        });
        register(Elements.MISTFLOW, (level, pos, el) -> {
            Vec3 center = new Vec3(pos.getX() + 0.5, pos.getY() + 0.5, pos.getZ() + 0.5);
            for (LivingEntity target : nearbyTargets(level, pos)) {
                Vec3 dir = center.subtract(target.position());
                if (dir.lengthSqr() > 0.001) {
                    target.setDeltaMovement(target.getDeltaMovement().add(dir.normalize().scale(-0.1)));
                }
            }
        });
    }

    private ElementEnvironmentRegistry() {
    }

    public static void register(Element element, EnvironmentHandler handler) {
        if (element != null && handler != null) {
            HANDLERS.put(element, handler);
        }
    }

    public static EnvironmentHandler get(Element element) {
        return element == null ? NOOP : HANDLERS.getOrDefault(element, NOOP);
    }

    public static void spawnTrace(ServerLevel level, BlockPos pos, Element element, int durationTicks) {
        if (level == null || pos == null || element == null || element.isPseudo()) {
            return;
        }
        LevelCombatCapability.get(level).ifPresent(world ->
                world.addOrRefreshTrace(pos, element, durationTicks));
    }

    public static void tickTraces(ServerLevel level, LevelCombatWorld world) {
        List<LevelCombatWorld.ActiveTrace> traces = world.mutableTraces();
        if (traces.isEmpty()) {
            return;
        }
        Iterator<LevelCombatWorld.ActiveTrace> it = traces.iterator();
        while (it.hasNext()) {
            LevelCombatWorld.ActiveTrace trace = it.next();
            int rem = trace.decrementRemaining();
            if (rem <= 0) {
                it.remove();
                continue;
            }
            if (rem % TRACE_INTERVAL == 0) {
                BlockPos pos = trace.pos();
                get(trace.element()).onEnvironment(level, pos, trace.element());
                level.sendParticles(trace.element().particle(),
                        pos.getX() + 0.5, pos.getY() + 0.5, pos.getZ() + 0.5,
                        4, 0.3, 0.3, 0.3, 0.01);
            }
        }
    }

    public static List<LivingEntity> nearbyTargets(ServerLevel level, BlockPos pos) {
        return level.getEntitiesOfClass(LivingEntity.class, new AABB(pos).inflate(2.0),
                e -> e.isAlive() && !(e instanceof Player));
    }
}
