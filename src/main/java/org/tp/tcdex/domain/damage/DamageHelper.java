package org.tp.tcdex.domain.damage;

import net.minecraft.core.particles.ParticleOptions;
import net.minecraft.server.level.ServerLevel;
import net.minecraft.world.damagesource.DamageSource;
import net.minecraft.world.entity.LivingEntity;
import net.minecraft.world.entity.player.Player;
import net.minecraft.world.phys.Vec3;
import org.tp.tcdex.api.element.Element;

import javax.annotation.Nullable;
import java.util.List;

/**
 * 统一的派生伤害、AOE 无敌帧释放与物理位移助手。
 *
 * <p>强制把 {@code target.invulnerableTime = 0} 收敛到单一入口，从根本上杜绝 AOE/DoT/反应伤害
 * 吞掉玩家后续普攻无敌帧的问题。</p>
 */
public final class DamageHelper {

    private DamageHelper() {
    }

    public static boolean hurtAndResetIFrames(LivingEntity target, DamageSource source, float amount) {
        if (target == null || !target.isAlive() || amount <= 0.0f || !Float.isFinite(amount)) {
            return false;
        }
        boolean hurt = target.hurt(source, amount);
        target.invulnerableTime = 0;
        return hurt;
    }

    public static DamageSource derivedOrMagicSource(LivingEntity fallbackTarget,
                                                    @Nullable LivingEntity attacker,
                                                    @Nullable Element element) {
        return attacker != null && element != null
                ? TcdexDamageSources.derivedElement(attacker, element)
                : fallbackTarget.damageSources().magic();
    }

    public static void derivedElementDamage(LivingEntity target, @Nullable LivingEntity attacker,
                                            @Nullable Element element, float damage) {
        if (target == null || !target.isAlive() || damage <= 0.0f || !Float.isFinite(damage)) {
            return;
        }
        hurtAndResetIFrames(target, derivedOrMagicSource(target, attacker, element), damage);
    }

    public static int derivedElementDamageAround(LivingEntity center, @Nullable LivingEntity attacker,
                                                 @Nullable Element element, float damage, float radius) {
        if (center == null || radius <= 0.0f || damage <= 0.0f || !Float.isFinite(damage)) {
            return 0;
        }
        DamageSource src = derivedOrMagicSource(center, attacker, element);
        List<LivingEntity> victims = center.level().getEntitiesOfClass(
                LivingEntity.class,
                center.getBoundingBox().inflate(radius),
                e -> e != center && e != attacker && e.isAlive() && !(e instanceof Player)
        );
        int hits = 0;
        for (LivingEntity victim : victims) {
            if (hurtAndResetIFrames(victim, src, damage)) {
                hits++;
            }
        }
        return hits;
    }

    public static void pushEntities(LivingEntity center, float radius, float intensity) {
        applyRadialImpulse(center, radius, intensity, false);
    }

    public static void pullEntities(LivingEntity center, float radius, float intensity) {
        applyRadialImpulse(center, radius, intensity, true);
    }

    private static void applyRadialImpulse(LivingEntity center, float radius, float intensity, boolean inward) {
        if (center == null || radius <= 0.0f || intensity <= 0.0f) {
            return;
        }
        Vec3 origin = center.position();
        for (LivingEntity entity : center.level().getEntitiesOfClass(
                LivingEntity.class,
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

    public static void spawnParticles(LivingEntity target, ParticleOptions particle) {
        if (target.level() instanceof ServerLevel serverLevel && particle != null) {
            serverLevel.sendParticles(particle,
                    target.getX(), target.getY() + 1.0, target.getZ(),
                    20, 0.4, 0.4, 0.4, 0.1);
        }
    }
}
