package org.tp.tcdex.reaction.module;

import net.minecraft.sounds.SoundEvents;
import net.minecraft.sounds.SoundSource;
import net.minecraft.world.entity.LivingEntity;
import net.minecraft.world.level.Level;
import org.tp.tcdex.reaction.ElementReaction;
import org.tp.tcdex.reaction.ElementReactionModule;
import org.tp.tcdex.reaction.ReactionContext;
import org.tp.tcdex.reaction.ReactionEffects;

/**
 * 新星类反应模块：小范围爆发，造成伤害并把周围敌人向外推。
 */
public class NovaReactionModule implements ElementReactionModule {

    /** 未配置伤害/范围时的兜底值 */
    private static final float DEFAULT_DAMAGE = 6.0f;
    private static final float DEFAULT_RADIUS = 3.0f;
    /** 范围溅射占主伤害的比例 */
    private static final float SPLASH_RATIO = 0.6f;
    /** 击退基础强度与 intensity 缩放 */
    private static final float PUSH_BASE = 0.35f;
    private static final float PUSH_PER_INTENSITY = 0.1f;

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
        float damage = effective.getDamage() > 0 ? effective.getDamage() : DEFAULT_DAMAGE;
        float radius = effective.getRadius() > 0 ? effective.getRadius() : DEFAULT_RADIUS;
        float push = PUSH_BASE + effective.getIntensity() * PUSH_PER_INTENSITY;
        Level level = context.getLevel();

        ReactionEffects.damage(target, source, effective.getAuraElement(), damage);
        ReactionEffects.damageAround(target, source, effective.getAuraElement(), damage * SPLASH_RATIO, radius);
        ReactionEffects.pushEntities(target, radius, push);

        ReactionEffects.spawnParticles(target, effective.getAuraElement().getParticle());
        level.playSound(null, target.getX(), target.getY(), target.getZ(),
                SoundEvents.GENERIC_EXPLODE, SoundSource.HOSTILE, 0.9F, 1.4F);
    }
}
