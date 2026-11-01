package org.tp.tcdex.core.util;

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
 * 视线射线与视角锥形目标检测工具（考虑方块碰撞遮挡并保证比较器传递性）。
 */
public final class PlayerTargeting {

    private static final double MIN_LOCK_DISTANCE = 0.5;

    private PlayerTargeting() {
    }

    @Nullable
    public static LivingEntity lookingAtLiving(LivingEntity viewer, float distance) {
        for (EntityHitResult hit : lookingAt(viewer, distance)) {
            if (hit.getEntity() instanceof LivingEntity living && living != viewer && living.isAlive()) {
                return living;
            }
        }
        return null;
    }

    public static List<EntityHitResult> lookingAt(LivingEntity viewer, float distance) {
        Level level = viewer.level();
        Vec3 start = viewer.getEyePosition();
        Vec3 end = start.add(viewer.getLookAngle().normalize().scale(distance));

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
        hits.sort(Comparator.comparingDouble(hit -> hit.getLocation().distanceToSqr(start)));
        return hits;
    }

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
            double angleScore = 1.0 - toEntity.dot(look);
            double distanceScore = eye.distanceTo(entity.position()) / distance;
            double score = angleScore * angleWeight + distanceScore * distanceWeight;
            if (score < bestScore) {
                bestScore = score;
                best = entity;
            }
        }
        return best;
    }

    public static boolean hasClearLineOfSight(Level level, Vec3 start, Vec3 end) {
        return level.clip(new ClipContext(start, end, ClipContext.Block.VISUAL, ClipContext.Fluid.NONE, null))
                .getType() == HitResult.Type.MISS;
    }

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
