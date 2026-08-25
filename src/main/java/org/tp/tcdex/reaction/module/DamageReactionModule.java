package org.tp.tcdex.reaction.module;

import net.minecraft.sounds.SoundEvents;
import net.minecraft.sounds.SoundSource;
import net.minecraft.world.entity.LivingEntity;
import net.minecraft.world.entity.player.Player;
import org.tp.tcdex.affinity.ElementAffinityManager;
import org.tp.tcdex.reaction.ElementReaction;
import org.tp.tcdex.reaction.ElementReactionModule;
import org.tp.tcdex.reaction.ReactionContext;
import org.tp.tcdex.reaction.ReactionEffects;

/**
 * 伤害类反应模块：对目标造成元素伤害，可带范围溅射（溅射为主伤害的 50%）。
 */
public class DamageReactionModule implements ElementReactionModule {

    /** 未配置伤害时的兜底值 */
    private static final float DEFAULT_DAMAGE = 4.0f;
    /** 范围溅射占主伤害的比例 */
    private static final float SPLASH_RATIO = 0.5f;

    private final ElementReaction reaction;

    public DamageReactionModule(ElementReaction reaction) {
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
        // 元素亲和：主/副亲和参与的反应额外强化
        if (source instanceof Player player) {
            damage *= ElementAffinityManager.getReactionMultiplier(player,
                    effective.getAuraElement(), effective.getTriggerElement());
        }

        ReactionEffects.damage(target, source, effective.getAuraElement(), damage);
        ReactionEffects.damageAround(target, source, effective.getAuraElement(),
                damage * SPLASH_RATIO, effective.getRadius());

        ReactionEffects.spawnParticles(target, effective.getAuraElement().getParticle());
        target.level().playSound(null, target.getX(), target.getY(), target.getZ(),
                SoundEvents.GENERIC_EXPLODE, SoundSource.HOSTILE, 0.8F, 1.4F);
    }
}
