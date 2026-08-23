package org.tp.tcdex.reaction.module;

import net.minecraft.sounds.SoundEvents;
import net.minecraft.sounds.SoundSource;
import net.minecraft.world.damagesource.DamageSource;
import net.minecraft.world.entity.LivingEntity;
import net.minecraft.world.entity.player.Player;
import org.tp.tcdex.damage.ModDamageSources;
import org.tp.tcdex.reaction.ElementReaction;
import org.tp.tcdex.reaction.ElementReactionModule;
import org.tp.tcdex.reaction.ReactionContext;
import org.tp.tcdex.reaction.ReactionEffects;

/**
 * 汲取类反应模块：对目标造成元素伤害，并治疗/强化来源。
 */
public class LeechReactionModule implements ElementReactionModule {

    private final ElementReaction reaction;

    public LeechReactionModule(ElementReaction reaction) {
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
        float damage = effective.getDamage() > 0 ? effective.getDamage() : 4.0f;

        DamageSource damageSource = source != null
                ? ModDamageSources.element(source, effective.getAuraElement())
                : target.damageSources().magic();
        target.hurt(damageSource, damage);

        if (source != null && source.isAlive()) {
            // intensity 作为汲取比例：默认 50%
            float ratio = effective.getIntensity() > 0 ? effective.getIntensity() : 1.0f;
            source.heal(Math.max(0.0f, damage * ratio * 0.5f));
        }

        ReactionEffects.spawnParticles(target, effective.getAuraElement().getParticle());
        target.level().playSound(null, target.getX(), target.getY(), target.getZ(),
                SoundEvents.PLAYER_LEVELUP, SoundSource.PLAYERS, 0.5F, 1.4F);
    }
}
