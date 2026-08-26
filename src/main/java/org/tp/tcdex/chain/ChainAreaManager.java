package org.tp.tcdex.chain;

import net.minecraft.core.particles.ParticleTypes;
import net.minecraft.resources.ResourceKey;
import net.minecraft.server.level.ServerLevel;
import net.minecraft.sounds.SoundEvents;
import net.minecraft.sounds.SoundSource;
import net.minecraft.world.entity.LivingEntity;
import net.minecraft.world.entity.player.Player;
import net.minecraft.world.level.Level;
import net.minecraft.world.phys.AABB;
import net.minecraft.world.phys.Vec3;
import org.tp.tcdex.element.Element;
import org.tp.tcdex.modifier.elemental.IElementalEntity;

import java.util.ArrayList;
import java.util.Iterator;
import java.util.List;

/**
 * 连携领域管理：元素风暴与原命裂隙。
 *
 * <p>v2 修复：领域记录所属维度（{@link ActiveArea#dimension}），只在对应维度结算。
 * 旧实现使用全局列表且不校验维度——每个维度的 LevelTick 都会重复扣减同一批
 * 领域的持续时间并跨维度造成伤害（风暴提前过期、伤害按维度数倍增）。</p>
 */
public final class ChainAreaManager {

    /** 元素风暴持续 5 秒 */
    public static final int STORM_DURATION = 100;
    /** 元素风暴半径 */
    public static final float STORM_RADIUS = 6.0f;
    /** 原命裂隙持续 8 秒 */
    public static final int RIFT_DURATION = 160;
    /** 原命裂隙半径 */
    public static final float RIFT_RADIUS = 8.0f;
    /** 领域触发间隔 */
    public static final int TICK_INTERVAL = 10;
    /** 领域每次触发的基础伤害 */
    public static final float AREA_DAMAGE = 1.5f;

    private static final List<ActiveArea> AREAS = new ArrayList<>();

    private ChainAreaManager() {
    }

    /** 活跃领域（可变类：每 tick 原地更新，替代旧 record 的先删后加） */
    private static final class ActiveArea {
        final ResourceKey<Level> dimension;
        final Vec3 center;
        final List<Element> elements;
        final float radius;
        final boolean rift;
        int remainingTicks;
        int tickCounter;

        ActiveArea(ResourceKey<Level> dimension, Vec3 center, List<Element> elements,
                   int remainingTicks, int tickCounter, float radius, boolean rift) {
            this.dimension = dimension;
            this.center = center;
            this.elements = elements;
            this.remainingTicks = remainingTicks;
            this.tickCounter = tickCounter;
            this.radius = radius;
            this.rift = rift;
        }
    }

    /** 生成元素风暴 */
    public static void spawnStorm(Level level, Vec3 center, List<Element> elements) {
        spawnStorm(level, center, elements, 1.0f, 1.0f);
    }

    /** 生成元素风暴（时长/半径缩放，供升格引爆强化） */
    public static void spawnStorm(Level level, Vec3 center, List<Element> elements,
                                  float durationScale, float radiusScale) {
        if (level.isClientSide || elements.isEmpty()) {
            return;
        }
        AREAS.add(new ActiveArea(level.dimension(), center, List.copyOf(elements),
                Math.round(STORM_DURATION * durationScale), 0, STORM_RADIUS * radiusScale, false));
        playSpawnSound(level, center, false);
    }

    /** 生成原命裂隙 */
    public static void spawnRift(Level level, Vec3 center, List<Element> elements) {
        spawnRift(level, center, elements, 1.0f, 1.0f);
    }

    /** 生成原命裂隙（时长/半径缩放，供升格引爆强化） */
    public static void spawnRift(Level level, Vec3 center, List<Element> elements,
                                 float durationScale, float radiusScale) {
        if (level.isClientSide || elements.isEmpty()) {
            return;
        }
        AREAS.add(new ActiveArea(level.dimension(), center, List.copyOf(elements),
                Math.round(RIFT_DURATION * durationScale), 0, RIFT_RADIUS * radiusScale, true));
        playSpawnSound(level, center, true);
    }

    /** 每 tick 更新领域（仅结算属于当前维度的领域） */
    public static void tick(Level level) {
        if (level.isClientSide) {
            return;
        }
        Iterator<ActiveArea> it = AREAS.iterator();
        while (it.hasNext()) {
            ActiveArea area = it.next();
            if (!area.dimension.equals(level.dimension())) {
                continue; // 其他维度由它们自己的 LevelTick 结算
            }
            area.remainingTicks--;
            area.tickCounter++;
            if (area.tickCounter % TICK_INTERVAL == 0) {
                applyTick(level, area);
            }
            if (area.remainingTicks <= 0) {
                it.remove();
            }
        }
    }

    /** 维度卸载时移除该维度的领域，避免跨存档残留继续伤害实体 */
    public static void clearDimension(ResourceKey<Level> dimension) {
        AREAS.removeIf(area -> area.dimension.equals(dimension));
    }

    /** 清空全部领域（服务端停止） */
    public static void clearAll() {
        AREAS.clear();
    }

    /**
     * 领域周期结算。
     *
     * <p>伤害<b>单次结算</b>：旧实现对每个元素各调用一次 {@code hurt}，
     * 由于无敌帧只有第一次生效——领域伤害与元素数量无关（多元素领域反而白算），
     * 元素印记却逐个施加。现改为总伤害一次结算（元素数量真实提升伤害），
     * 印记照常逐元素施加。</p>
     */
    private static void applyTick(Level level, ActiveArea area) {
        AABB box = new AABB(area.center, area.center).inflate(area.radius);
        float totalDamage = AREA_DAMAGE * area.elements.size();
        for (LivingEntity entity : level.getEntitiesOfClass(LivingEntity.class, box,
                e -> e.isAlive() && !(e instanceof Player))) {
            entity.hurt(entity.damageSources().magic(), totalDamage);
            // 释放无敌帧：领域每 10 tick 一跳，若不重置会被上一跳留下的 20 tick
            // 无敌帧吞掉下一跳（风暴/裂隙自吞伤害频率减半），且吞掉玩家后续普攻。
            entity.invulnerableTime = 0;
            for (Element element : area.elements) {
                IElementalEntity.of(entity).addElementState(element, 1, 100);
            }
        }
        if (level instanceof ServerLevel serverLevel) {
            for (Element element : area.elements) {
                serverLevel.sendParticles(element.getParticle(),
                        area.center.x, area.center.y + 0.5, area.center.z,
                        4, area.radius * 0.25, area.radius * 0.25, area.radius * 0.25, 0.01);
            }
        }
    }

    private static void playSpawnSound(Level level, Vec3 center, boolean rift) {
        level.playSound(null, center.x, center.y, center.z,
                rift ? SoundEvents.DRAGON_FIREBALL_EXPLODE : SoundEvents.FIREWORK_ROCKET_LAUNCH,
                SoundSource.PLAYERS, 0.8F, 1.3F);
        if (level instanceof ServerLevel serverLevel) {
            serverLevel.sendParticles(rift ? ParticleTypes.DRAGON_BREATH : ParticleTypes.FIREWORK,
                    center.x, center.y + 1, center.z, 40, 0.5, 0.5, 0.5, 0.1);
        }
    }
}
