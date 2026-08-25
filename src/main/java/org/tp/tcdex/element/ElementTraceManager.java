package org.tp.tcdex.element;

import net.minecraft.core.BlockPos;
import net.minecraft.resources.ResourceKey;
import net.minecraft.server.level.ServerLevel;
import net.minecraft.world.level.Level;

import java.util.ArrayList;
import java.util.HashMap;
import java.util.Iterator;
import java.util.List;
import java.util.Map;

/**
 * 短时元素痕迹管理器（轻量环境互动）。
 *
 * <p>元素攻击/反应落点留下痕迹，持续短暂时间后消散；期间对附近实体产生轻微的
 * 对应元素效果（交由 {@link ElementBehaviorRegistry} 分派），并持续播放元素粒子。</p>
 *
 * <p><b>存储</b>：按维度 {@link ResourceKey} 分桶——旧实现在痕迹里<b>强引用 Level 对象</b>
 * 且用 {@code TRACES.indexOf} + {@code set} 重建不可变 record，既泄漏世界实例
 * （维度卸载后 Level 无法回收）又是 O(n²)。现改为可变对象原地递减 + 维度 key 分桶，
 * 并提供 {@link #clearDimension} / {@link #clearAll} 供卸载时清理。</p>
 */
public final class ElementTraceManager {

    /** 默认痕迹时长（tick，5 秒） */
    public static final int DEFAULT_DURATION = 100;
    /** 环境效果结算间隔（tick） */
    private static final int EFFECT_INTERVAL = 10;
    /** 粒子播放间隔（tick） */
    private static final int PARTICLE_INTERVAL = 10;
    /** 单维度痕迹上限：AOE 洪泛保护 */
    private static final int MAX_PER_DIMENSION = 512;

    private static final Map<ResourceKey<Level>, List<Trace>> TRACES = new HashMap<>();

    private ElementTraceManager() {
    }

    /** 一条元素痕迹（可变：剩余时间原地递减） */
    private static final class Trace {
        final BlockPos pos;
        final Element element;
        int remainingTicks;

        Trace(BlockPos pos, Element element, int remainingTicks) {
            this.pos = pos;
            this.element = element;
            this.remainingTicks = remainingTicks;
        }
    }

    /** 生成一条元素痕迹（同位置同元素刷新时长） */
    public static void spawn(ServerLevel level, BlockPos pos, Element element, int duration) {
        if (element == null) {
            return;
        }
        List<Trace> list = TRACES.computeIfAbsent(level.dimension(), k -> new ArrayList<>());
        BlockPos immutable = pos.immutable();
        for (Trace trace : list) {
            if (trace.pos.equals(immutable) && element.equals(trace.element)) {
                trace.remainingTicks = Math.max(trace.remainingTicks, Math.max(1, duration));
                return;
            }
        }
        if (list.size() >= MAX_PER_DIMENSION) {
            list.remove(0);
        }
        list.add(new Trace(immutable, element, Math.max(1, duration)));
    }

    /** 每 tick 更新该维度的痕迹 */
    public static void tick(ServerLevel level) {
        List<Trace> list = TRACES.get(level.dimension());
        if (list == null || list.isEmpty()) {
            return;
        }
        Iterator<Trace> it = list.iterator();
        while (it.hasNext()) {
            Trace trace = it.next();
            if (--trace.remainingTicks <= 0) {
                it.remove();
                continue;
            }
            if (trace.remainingTicks % EFFECT_INTERVAL == 0) {
                ElementBehaviorRegistry.get(trace.element).onEnvironment(level, trace.pos, trace.element);
            }
            if (trace.remainingTicks % PARTICLE_INTERVAL == 0) {
                level.sendParticles(trace.element.getParticle(),
                        trace.pos.getX() + 0.5, trace.pos.getY() + 0.5, trace.pos.getZ() + 0.5,
                        4, 0.3, 0.3, 0.3, 0.01);
            }
        }
        if (list.isEmpty()) {
            TRACES.remove(level.dimension());
        }
    }

    /** 维度卸载时清理该维度痕迹 */
    public static void clearDimension(ResourceKey<Level> dimension) {
        TRACES.remove(dimension);
    }

    /** 清空全部痕迹（服务端停止） */
    public static void clearAll() {
        TRACES.clear();
    }
}
