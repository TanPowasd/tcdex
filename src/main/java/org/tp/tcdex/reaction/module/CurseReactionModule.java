package org.tp.tcdex.reaction.module;

import net.minecraft.sounds.SoundEvents;
import net.minecraft.sounds.SoundSource;
import net.minecraft.world.effect.MobEffectInstance;
import net.minecraft.world.effect.MobEffects;
import net.minecraft.world.entity.LivingEntity;
import net.minecraft.world.entity.player.Player;
import org.tp.tcdex.reaction.ElementReaction;
import org.tp.tcdex.reaction.ElementReactionModule;
import org.tp.tcdex.reaction.ReactionContext;
import org.tp.tcdex.reaction.ReactionEffects;

/**
 * 诅咒类反应模块：给目标施加虚弱/缓慢/中毒等负面状态，可选小范围扩散。
 */
public class CurseReactionModule implements ElementReactionModule {

    private final ElementReaction reaction;

    public CurseReactionModule(ElementReaction reaction) {
        this.reaction = reaction;
    }

    @Override
    public ElementReaction getReaction() {
        return reaction;
    }

    @Override
    public void onTrigger(ReactionContext context) {
        LivingEntity target = context.getTarget();
        ElementReaction effective = context.getReaction();
        int duration = effective.getDuration();
        int amplifier = Math.max(0, (int) effective.getIntensity() - 1);

        target.addEffect(new MobEffectInstance(MobEffects.WEAKNESS, duration, amplifier, false, true));
        target.addEffect(new MobEffectInstance(MobEffects.MOVEMENT_SLOWDOWN, duration, amplifier, false, true));
        if (effective.getIntensity() >= 3) {
            target.addEffect(new MobEffectInstance(MobEffects.POISON, Math.max(1, duration / 2), 0, false, true));
        }

        if (effective.getRadius() > 0) {
            float radius = effective.getRadius();
            for (LivingEntity entity : context.getLevel().getEntitiesOfClass(LivingEntity.class,
                    target.getBoundingBox().inflate(radius),
                    e -> e != target && e != context.getSource() && e.isAlive() && !(e instanceof Player))) {
                entity.addEffect(new MobEffectInstance(MobEffects.WEAKNESS, duration, Math.max(0, amplifier - 1), false, true));
                entity.addEffect(new MobEffectInstance(MobEffects.MOVEMENT_SLOWDOWN, duration, Math.max(0, amplifier - 1), false, true));
            }
        }

        ReactionEffects.spawnParticles(target, effective.getAuraElement().getParticle());
        target.level().playSound(null, target.getX(), target.getY(), target.getZ(),
                SoundEvents.GENERIC_EXTINGUISH_FIRE, SoundSource.HOSTILE, 0.6F, 1.0F);
    }
}
