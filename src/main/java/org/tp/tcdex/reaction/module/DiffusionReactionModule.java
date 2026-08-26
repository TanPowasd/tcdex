package org.tp.tcdex.reaction.module;

import net.minecraft.sounds.SoundEvents;
import net.minecraft.sounds.SoundSource;
import net.minecraft.world.entity.LivingEntity;
import net.minecraft.world.entity.player.Player;
import net.minecraft.world.level.Level;
import org.tp.tcdex.element.Element;
import org.tp.tcdex.element.Elements;
import org.tp.tcdex.modifier.elemental.IElementalEntity;
import org.tp.tcdex.reaction.ElementReaction;
import org.tp.tcdex.reaction.ElementReactionModule;
import org.tp.tcdex.reaction.ReactionContext;
import org.tp.tcdex.reaction.ReactionEffects;

/**
 * 扩散类反应模块。
 */
public class DiffusionReactionModule implements ElementReactionModule {

    private final ElementReaction reaction;

    public DiffusionReactionModule(ElementReaction reaction) {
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
        float radius = effective.getRadius() > 0 ? effective.getRadius() : 3.0f;
        Level level = context.getLevel();
        // 扩散层数/时长读 effective：旧实现硬编码 (1, 100)，整条数值管线
        // （匠魂 modifyReactionDuration、精通 getDurationMultiplier、共鸣）算出的
        // duration 被丢弃，且烈日 25 层/冰影 50 层的 stacksPerHit 语义被抹平
        // （扩散出去的烈日永远攒不到 Ignite 阈值，审计 #33）。
        float stacks = Math.max(1.0f, effective.getAuraElement().getStacksPerHit());
        int duration = effective.getDuration() > 0 ? effective.getDuration() : 100;
        for (LivingEntity entity : level.getEntitiesOfClass(LivingEntity.class,
                target.getBoundingBox().inflate(radius),
                e -> e != target && e != context.getSource() && e.isAlive() && !(e instanceof Player))) {
            IElementalEntity.of(entity).addElementState(effective.getAuraElement(), stacks, duration);
            // 虚空扩散（虚空+罡流）的「致盲」特色效果（审计 #19：旧实现放在
            // CONTROL 模块里因反应类型是 DIFFUSION 而永不执行）。
            if (isVoidMistflow(effective)) {
                entity.addEffect(new net.minecraft.world.effect.MobEffectInstance(
                        net.minecraft.world.effect.MobEffects.BLINDNESS, duration, 0, false, true));
            }
        }
        ReactionEffects.spawnParticles(target, effective.getAuraElement().getParticle());
        level.playSound(null, target.getX(), target.getY(), target.getZ(),
                SoundEvents.FIREWORK_ROCKET_LAUNCH, SoundSource.HOSTILE, 0.6F, 1.4F);
    }

    /** 虚空扩散（虚空+罡流，任一侧为附着） */
    private static boolean isVoidMistflow(ElementReaction reaction) {
        Element aura = reaction.getAuraElement();
        Element trigger = reaction.getTriggerElement();
        return (org.tp.tcdex.element.Elements.VOID.equals(aura) && org.tp.tcdex.element.Elements.MISTFLOW.equals(trigger))
                || (org.tp.tcdex.element.Elements.MISTFLOW.equals(aura) && org.tp.tcdex.element.Elements.VOID.equals(trigger));
    }
}
