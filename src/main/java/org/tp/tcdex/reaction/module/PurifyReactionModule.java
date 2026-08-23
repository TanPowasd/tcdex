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
 * 净化类反应模块：清除目标/来源的常见负面状态，并给予短暂伤害抗性。
 */
public class PurifyReactionModule implements ElementReactionModule {

    private final ElementReaction reaction;

    public PurifyReactionModule(ElementReaction reaction) {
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
        int duration = Math.max(40, effective.getDuration());

        receiver.removeEffect(MobEffects.MOVEMENT_SLOWDOWN);
        receiver.removeEffect(MobEffects.WEAKNESS);
        receiver.removeEffect(MobEffects.POISON);
        receiver.removeEffect(MobEffects.HUNGER);
        receiver.removeEffect(MobEffects.BLINDNESS);
        receiver.removeEffect(MobEffects.WITHER);
        receiver.removeEffect(MobEffects.CONFUSION);
        receiver.removeEffect(MobEffects.DIG_SLOWDOWN);

        int amplifier = Math.max(0, (int) effective.getIntensity() - 1);
        receiver.addEffect(new MobEffectInstance(MobEffects.DAMAGE_RESISTANCE, duration, amplifier, false, true));

        ReactionEffects.spawnParticles(receiver, effective.getAuraElement().getParticle());
        receiver.level().playSound(null, receiver.getX(), receiver.getY(), receiver.getZ(),
                SoundEvents.FIREWORK_ROCKET_LAUNCH, SoundSource.PLAYERS, 0.6F, 1.3F);
    }
}
