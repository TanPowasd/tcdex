package org.tp.tcdex.reaction.module;

import net.minecraft.sounds.SoundEvents;
import net.minecraft.sounds.SoundSource;
import net.minecraft.world.effect.MobEffectInstance;
import net.minecraft.world.effect.MobEffects;
import net.minecraft.world.entity.LivingEntity;
import org.tp.tcdex.reaction.ElementReaction;
import org.tp.tcdex.reaction.ElementReactionModule;
import org.tp.tcdex.reaction.ReactionContext;
import org.tp.tcdex.reaction.ReactionEffects;

/**
 * 增益类反应模块：给来源（无来源时给目标）施加正面状态。
 */
public class BuffReactionModule implements ElementReactionModule {

    private final ElementReaction reaction;

    public BuffReactionModule(ElementReaction reaction) {
        this.reaction = reaction;
    }

    @Override
    public ElementReaction getReaction() {
        return reaction;
    }

    @Override
    public void onTrigger(ReactionContext context) {
        LivingEntity receiver = context.getSource() != null ? context.getSource() : context.getTarget();
        ElementReaction effective = context.getReaction();
        int duration = effective.getDuration();
        int amplifier = Math.max(0, (int) effective.getIntensity() - 1);

        receiver.addEffect(new MobEffectInstance(MobEffects.DAMAGE_BOOST, duration, amplifier, false, true));
        if (effective.getIntensity() >= 2) {
            receiver.addEffect(new MobEffectInstance(MobEffects.MOVEMENT_SPEED, duration, amplifier, false, true));
        }
        if (effective.getIntensity() >= 3) {
            receiver.addEffect(new MobEffectInstance(MobEffects.ABSORPTION, duration, amplifier, false, true));
        }

        ReactionEffects.spawnParticles(receiver, effective.getAuraElement().getParticle());
        receiver.level().playSound(null, receiver.getX(), receiver.getY(), receiver.getZ(),
                SoundEvents.BEACON_POWER_SELECT, SoundSource.PLAYERS, 0.7F, 1.3F);
    }
}
