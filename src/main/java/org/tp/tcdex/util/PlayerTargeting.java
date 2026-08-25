package org.tp.tcdex.util;

import net.minecraft.world.entity.Entity;
import net.minecraft.world.entity.LivingEntity;
import net.minecraft.world.level.ClipContext;
import net.minecraft.world.level.Level;
import net.minecraft.world.phys.AABB;
import net.minecraft.world.phys.BlockHitResult;
import net.minecraft.world.phys.EntityHitResult;
import net.minecraft.world.phys.HitResult;
import net.minecraft.world.phys.Vec3;

import javax.annotation.Nullable;
import java.util.ArrayList;
import java.util.Comparator;
import java.util.List;

/**
 * 视线 / 锥形范围实体检测工具。
 *
 * <p>取代旧 {@code TcdexF}：那个类里 4 个方法中有 3 个从未被调用，
 * 唯一在用的射线检测存在两个真实缺陷：
 * <ul>
 *   <li><b>比较器违反契约</b>：{@code a < b ? -1 : 1} 在距离相等时返回 1，
 *       TimSort 可能抛 {@code IllegalArgumentException: Comparison method violates its general contract}；</li>
 *   <li><b>最近命中不是生物就整体失败</b>：一个展示框/盔甲架挡在怪物前面，
 *       整个检测直接返回 null，指令报「没有目标」。</li>
 * </ul>
 * 现在按距离稳定排序，并返回<b>最近的生物</b>命中。</p>
 */
public final class PlayerTargeting {

    /** 最小锁定距离（避免锁定自身） */
    private static final double MIN_LOCK_DISTANCE = 0.5;

    private PlayerTargeting() {
    }

    /**
     * 获取视线方向上最近的生物（考虑方块遮挡）。
     *
     * @param viewer   观察者
     * @param distance 最大检测距离（格）
     * @return 最近的生物；无命中返回 null
     */
    @Nullable
    public static LivingEntity lookingAtLiving(LivingEntity viewer, float distance) {
        for (EntityHitResult hit : lookingAt(viewer, distance)) {
            if (hit.getEntity() instanceof LivingEntity living && living != viewer && living.isAlive()) {
                return living;
            }
        }
        return null;
    }

    /**
     * 射线检测：获取视线方向上的全部实体命中，按距离从近到远排序。
     *
     * <p>先用方块碰撞裁剪终点，因此墙后的实体不会被命中。</p>
     */
    public static List<EntityHitResult> lookingAt(LivingEntity viewer, float distance) {
        Level level = viewer.level();
        Vec3 start = viewer.getEyePosition();
        Vec3 end = start.add(viewer.getLookAngle().normalize().scale(distance));

        // 方块遮挡：把终点裁剪到第一个碰撞方块
        BlockHitResult blockHit = level.clip(new ClipContext(
                start, end, ClipContext.Block.COLLIDER, ClipContext.Fluid.NONE, viewer));
        Vec3 clippedEnd = blockHit.getLocation();

        AABB searchBox = viewer.getBoundingBox().expandTowards(clippedEnd.subtract(start)).inflate(1.0);
        List<EntityHitResult> hits = new ArrayList<>();
        for (Entity entity : level.getEntities(viewer, searchBox, e -> e.isPickable() && e.isAlive())) {
            Vec3 intersection = entity.getBoundingBox().clip(start, clippedEnd).orElse(null);
            if (intersection != null) {
                hits.add(new EntityHitResult(entity, intersection));
            }
        }
        // 稳定的距离比较（相等返回 0，符合 Comparator 契约）
        hits.sort(Comparator.comparingDouble(hit -> hit.getLocation().distanceToSqr(start)));
        return hits;
    }

    /**
     * 锥形范围检测：获取视角锥体内的全部生物，按距离从近到远排序。
     *
     * @param viewer     观察者（自动排除）
     * @param distance   锥高（最大距离）
     * @param coneRadius 锥底半径（在最大距离处）
     */
    public static List<LivingEntity> inCone(LivingEntity viewer, float distance, float coneRadius) {
        Vec3 tip = viewer.getEyePosition();
        Vec3 direction = viewer.getLookAngle().normalize();
        double allowedAngle = Math.atan2(coneRadius, distance);

        AABB searchBox = viewer.getBoundingBox().inflate(distance);
        List<LivingEntity> result = new ArrayList<>();
        for (Entity entity : viewer.level().getEntities(viewer, searchBox,
                e -> e instanceof LivingEntity && e.isAlive() && !e.isSpectator() && e != viewer)) {
            if (withinCone(tip, direction, entity.position(), distance, allowedAngle)) {
                result.add((LivingEntity) entity);
            }
        }
        result.sort(Comparator.comparingDouble(e -> e.distanceToSqr(viewer)));
        return result;
    }

    /**
     * 锥形范围内「最贴近准星」的生物：按角度偏差与距离加权评分取最优。
     *
     * @param angleWeight    角度偏差权重（推荐 0.7~0.8）
     * @param distanceWeight 距离权重（推荐 0.2~0.3）
     */
    @Nullable
    public static LivingEntity bestInCone(LivingEntity viewer, float distance, float coneRadius,
                                          double angleWeight, double distanceWeight) {
        List<LivingEntity> candidates = inCone(viewer, distance, coneRadius);
        if (candidates.isEmpty()) {
            return null;
        }
        Vec3 eye = viewer.getEyePosition();
        Vec3 look = viewer.getLookAngle().normalize();
        LivingEntity best = null;
        double bestScore = Double.MAX_VALUE;
        for (LivingEntity entity : candidates) {
            Vec3 toEntity = entity.getEyePosition().subtract(eye).normalize();
            double angleScore = 1.0 - toEntity.dot(look);           // 0 = 完全对准
            double distanceScore = eye.distanceTo(entity.position()) / distance;
            double score = angleScore * angleWeight + distanceScore * distanceWeight;
            if (score < bestScore) {
                bestScore = score;
                best = entity;
            }
        }
        return best;
    }

    /** 两点之间是否没有视觉遮挡 */
    public static boolean hasClearLineOfSight(Level level, Vec3 start, Vec3 end) {
        return level.clip(new ClipContext(start, end, ClipContext.Block.VISUAL, ClipContext.Fluid.NONE, null))
                .getType() == HitResult.Type.MISS;
    }

    /** 点是否落在锥体内 */
    private static boolean withinCone(Vec3 tip, Vec3 direction, Vec3 point,
                                      double maxDistance, double allowedAngle) {
        Vec3 toPoint = point.subtract(tip);
        double length = toPoint.length();
        if (length > maxDistance || length < MIN_LOCK_DISTANCE) {
            return false;
        }
        double dot = Math.max(-1.0, Math.min(1.0, toPoint.normalize().dot(direction)));
        return Math.acos(dot) <= allowedAngle;
    }
}
