package org.tp.tcdex.reaction;

import net.minecraft.core.particles.ParticleOptions;
import net.minecraft.server.level.ServerLevel;
import net.minecraft.world.damagesource.DamageSource;
import net.minecraft.world.entity.LivingEntity;
import net.minecraft.world.entity.player.Player;
import net.minecraft.world.level.Level;
import net.minecraft.world.phys.Vec3;
import org.tp.tcdex.damage.ModDamageSources;
import org.tp.tcdex.element.Element;

import javax.annotation.Nullable;

/**
 * 元素反应通用效果工具：伤害施加、视觉表现、范围位移。
 *
 * <p><b>为什么反应伤害必须走这里</b>：
 * <ul>
 *   <li><b>派生伤害源</b>——反应伤害用 {@link ModDamageSources#derivedElement}，
 *       带元素身份（吃抗性/算适应/正确死亡消息）但不会再次触发元素反应；
 *       旧实现用普通元素伤害源，融化产生的冰影伤害会立刻引发下一条冰影反应；</li>
 *   <li><b>释放无敌帧</b>——{@code LivingEntity#hurt} 会给目标 20 tick 无敌帧，
 *       期间所有非「无视无敌帧」的伤害<b>静默丢弃</b>。旧实现的反应/关键词 AOE
 *       会把周围一整片敌人的无敌帧借走一整秒，导致玩家普攻、队友伤害、
 *       怪物互殴全部失效整秒。结算后立即重置。</li>
 * </ul></p>
 */
public final class ReactionEffects {

    private ReactionEffects() {
    }

    /**
     * 施加一次反应伤害（派生元素伤害源 + 结算后释放无敌帧）。
     *
     * @param target  受击目标
     * @param source  伤害归属者（null → 退回魔法伤害）
     * @param element 元素身份
     * @param damage  伤害值
     */
    public static void damage(LivingEntity target, @Nullable LivingEntity source,
                              Element element, float damage) {
        if (damage <= 0 || !target.isAlive()) {
            return;
        }
        target.hurt(damageSource(target, source, element), damage);
        target.invulnerableTime = 0;
    }

    /**
     * 对范围内的非玩家敌人施加反应伤害。
     *
     * @param center 范围中心（自身不受影响）
     * @param radius 半径（&le;0 直接返回）
     * @return 命中数量
     */
    public static int damageAround(LivingEntity center, @Nullable LivingEntity source,
                                   Element element, float damage, float radius) {
        if (radius <= 0 || damage <= 0) {
            return 0;
        }
        DamageSource damageSource = damageSource(center, source, element);
        int hits = 0;
        for (LivingEntity entity : center.level().getEntitiesOfClass(LivingEntity.class,
                center.getBoundingBox().inflate(radius),
                e -> e != center && e != source && e.isAlive() && !(e instanceof Player))) {
            entity.hurt(damageSource, damage);
            entity.invulnerableTime = 0;
            hits++;
        }
        return hits;
    }

    /** 构造反应伤害源：有归属者用派生元素伤害，否则退回魔法伤害 */
    public static DamageSource damageSource(LivingEntity target, @Nullable LivingEntity source, Element element) {
        return source != null && element != null
                ? ModDamageSources.derivedElement(source, element)
                : target.damageSources().magic();
    }

    /** 在目标位置播放元素粒子 */
    public static void spawnParticles(LivingEntity target, ParticleOptions particle) {
        if (target.level() instanceof ServerLevel serverLevel) {
            serverLevel.sendParticles(particle, target.getX(), target.getY() + 1.0, target.getZ(),
                    20, 0.4, 0.4, 0.4, 0.1);
        }
    }

    /** 把周围非玩家实体拉向中心（重力坍缩等） */
    public static void pullEntities(LivingEntity center, float radius, float intensity) {
        applyRadialImpulse(center, radius, intensity, true);
    }

    /** 把周围非玩家实体推离中心（新星爆发等） */
    public static void pushEntities(LivingEntity center, float radius, float intensity) {
        applyRadialImpulse(center, radius, intensity, false);
    }

    /** 径向冲量：inward = true 拉向中心，false 推离中心 */
    private static void applyRadialImpulse(LivingEntity center, float radius, float intensity, boolean inward) {
        if (radius <= 0 || intensity <= 0) {
            return;
        }
        Level level = center.level();
        Vec3 origin = center.position();
        for (LivingEntity entity : level.getEntitiesOfClass(LivingEntity.class,
                center.getBoundingBox().inflate(radius),
                e -> e != center && e.isAlive() && !(e instanceof Player))) {
            Vec3 delta = inward ? origin.subtract(entity.position()) : entity.position().subtract(origin);
            if (delta.lengthSqr() < 0.0001) {
                continue;
            }
            entity.setDeltaMovement(entity.getDeltaMovement().add(delta.normalize().scale(intensity)));
            entity.hurtMarked = true;
        }
    }
}
