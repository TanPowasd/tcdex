package org.tp.tcdex.reaction.module;

import net.minecraft.sounds.SoundEvents;
import net.minecraft.sounds.SoundSource;
import net.minecraft.world.damagesource.DamageSource;
import net.minecraft.world.entity.LivingEntity;
import net.minecraft.world.entity.player.Player;
import net.minecraft.world.level.Level;
import net.minecraft.world.phys.Vec3;
import org.tp.tcdex.damage.ModDamageSources;
import org.tp.tcdex.reaction.ElementReaction;
import org.tp.tcdex.reaction.ElementReactionModule;
import org.tp.tcdex.reaction.ReactionContext;
import org.tp.tcdex.reaction.ReactionEffects;

/**
 * 新星类反应模块：小范围爆发，造成伤害并把周围敌人向外推。
 */
public class NovaReactionModule implements ElementReactionModule {

    private final ElementReaction reaction;

    public NovaReactionModule(ElementReaction reaction) {
        this.reaction = reaction;
    }

    @Override
    public ElementReaction getReaction() {
        return reaction;
    }

    @Override
    public void onTrigger(ReactionContext context) {
        LivingEntity target = context.getTarget();
        LivingEntity source = context.getSource();
        ElementReaction effective = context.getReaction();
        float damage = effective.getDamage() > 0 ? effective.getDamage() : 6.0f;
        float radius = effective.getRadius() > 0 ? effective.getRadius() : 3.0f;
        float push = 0.35f + effective.getIntensity() * 0.1f;
        Level level = context.getLevel();

        DamageSource damageSource = source != null
                ? ModDamageSources.element(source, effective.getAuraElement())
                : target.damageSources().magic();
        target.hurt(damageSource, damage);

        for (LivingEntity entity : level.getEntitiesOfClass(LivingEntity.class,
                target.getBoundingBox().inflate(radius),
                e -> e != target && e.isAlive() && !(e instanceof Player))) {
            entity.hurt(damageSource, damage * 0.6f);
            Vec3 away = entity.position().subtract(target.position());
            if (away.lengthSqr() < 0.0001) {
                continue;
            }
            entity.setDeltaMovement(entity.getDeltaMovement().add(away.normalize().scale(push)));
            entity.hurtMarked = true;
        }

        ReactionEffects.spawnParticles(target, effective.getAuraElement().getParticle());
        level.playSound(null, target.getX(), target.getY(), target.getZ(),
                SoundEvents.GENERIC_EXPLODE, SoundSource.HOSTILE, 0.9F, 1.4F);
    }
}
