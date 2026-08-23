package org.tp.tcdex.element;

import net.minecraft.core.BlockPos;
import net.minecraft.core.particles.ParticleTypes;
import net.minecraft.server.level.ServerLevel;
import net.minecraft.world.effect.MobEffectInstance;
import net.minecraft.world.effect.MobEffects;
import net.minecraft.world.entity.LivingEntity;
import net.minecraft.world.entity.player.Player;
import net.minecraft.world.level.Level;
import net.minecraft.world.phys.AABB;
import org.tp.tcdex.modifier.elemental.IElementalEntity;

import java.util.ArrayList;
import java.util.Iterator;
import java.util.List;

/**
 * 短时元素痕迹管理器（轻量环境互动）。
 *
 * <p>元素攻击/反应落点留下痕迹，持续短暂时间后消散。
 * 痕迹会对附近实体产生轻微的对应元素效果，并持续播放元素粒子。</p>
 */
public final class ElementTraceManager {

    /** 默认痕迹时长（tick，5 秒） */
    public static final int DEFAULT_DURATION = 100;
    private static final int EFFECT_INTERVAL = 10;
    private static final float TRACE_RADIUS = 2.0f;

    private record Trace(Level dimension, BlockPos pos, Element element, int remainingTicks) {
    }

    private static final List<Trace> TRACES = new ArrayList<>();

    private ElementTraceManager() {
    }

    /** 生成一条元素痕迹 */
    public static void spawn(ServerLevel level, BlockPos pos, Element element, int duration) {
        if (element == null) {
            return;
        }
        TRACES.removeIf(t -> t.dimension() == level && t.pos().equals(pos) && t.element().equals(element));
        TRACES.add(new Trace(level, pos.immutable(), element, Math.max(1, duration)));
    }

    /** 每 tick 更新痕迹 */
    public static void tick(ServerLevel level) {
        Iterator<Trace> it = TRACES.iterator();
        while (it.hasNext()) {
            Trace trace = it.next();
            if (trace.dimension() != level) {
                continue;
            }
            int remaining = trace.remainingTicks() - 1;
            if (remaining <= 0) {
                it.remove();
                continue;
            }
            TRACES.set(TRACES.indexOf(trace), new Trace(trace.dimension(), trace.pos(), trace.element(), remaining));
            if (remaining % EFFECT_INTERVAL == 0) {
                applyEffect(level, trace);
            }
            if (remaining % 10 == 0) {
                level.sendParticles(trace.element().getParticle(),
                        trace.pos().getX() + 0.5, trace.pos().getY() + 0.5, trace.pos().getZ() + 0.5,
                        4, 0.3, 0.3, 0.3, 0.01);
            }
        }
    }

    private static void applyEffect(ServerLevel level, Trace trace) {
        // 阶段 2：元素环境效果统一交给 ElementBehavior 处理，去除硬编码 switch
        ElementBehaviorRegistry.get(trace.element()).onEnvironment(level, trace.pos(), trace.element());
    }
}
