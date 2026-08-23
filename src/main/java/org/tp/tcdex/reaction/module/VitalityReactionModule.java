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
 * 生机类反应模块：治疗来源/目标，并附加再生效果。
 */
public class VitalityReactionModule implements ElementReactionModule {

    private final ElementReaction reaction;

    public VitalityReactionModule(ElementReaction reaction) {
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
        float heal = effective.getDamage() > 0 ? effective.getDamage() : 4.0f;
        if (receiver.isAlive()) {
            receiver.heal(heal);
        }
        int amplifier = Math.max(0, (int) effective.getIntensity() - 1);
        receiver.addEffect(new MobEffectInstance(MobEffects.REGENERATION,
                Math.max(1, effective.getDuration()), amplifier, false, true));

        ReactionEffects.spawnParticles(receiver, effective.getAuraElement().getParticle());
        receiver.level().playSound(null, receiver.getX(), receiver.getY(), receiver.getZ(),
                SoundEvents.PLAYER_LEVELUP, SoundSource.PLAYERS, 0.5F, 1.5F);
    }
}
