package org.tp.tcdex.reaction.module;

import net.minecraft.sounds.SoundEvents;
import net.minecraft.sounds.SoundSource;
import net.minecraft.world.entity.LivingEntity;
import org.tp.tcdex.reaction.ElementReaction;
import org.tp.tcdex.reaction.ElementReactionModule;
import org.tp.tcdex.reaction.ReactionContext;
import org.tp.tcdex.reaction.ReactionEffects;

/**
 * 汲取类反应模块：对目标造成元素伤害，并按比例治疗来源。
 */
public class LeechReactionModule implements ElementReactionModule {

    /** 未配置伤害时的兜底值 */
    private static final float DEFAULT_DAMAGE = 4.0f;
    /** 汲取基准比例（intensity 在此之上缩放） */
    private static final float LEECH_BASE_RATIO = 0.5f;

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
        float damage = effective.getDamage() > 0 ? effective.getDamage() : DEFAULT_DAMAGE;

        ReactionEffects.damage(target, source, effective.getAuraElement(), damage);

        if (source != null && source.isAlive()) {
            // intensity 作为汲取倍率（未配置视为 1.0），基准比例 50%
            float ratio = effective.getIntensity() > 0 ? effective.getIntensity() : 1.0f;
            source.heal(Math.max(0.0f, damage * ratio * LEECH_BASE_RATIO));
        }

        ReactionEffects.spawnParticles(target, effective.getAuraElement().getParticle());
        target.level().playSound(null, target.getX(), target.getY(), target.getZ(),
                SoundEvents.PLAYER_LEVELUP, SoundSource.PLAYERS, 0.5F, 1.4F);
    }
}
