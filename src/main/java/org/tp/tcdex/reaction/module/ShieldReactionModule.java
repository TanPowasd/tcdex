package org.tp.tcdex.reaction.module;

import net.minecraft.sounds.SoundEvents;
import net.minecraft.sounds.SoundSource;
import net.minecraft.world.effect.MobEffectInstance;
import net.minecraft.world.effect.MobEffects;
import net.minecraft.world.entity.LivingEntity;
import org.tp.tcdex.element.Element;
import org.tp.tcdex.element.Elements;
import org.tp.tcdex.reaction.ElementReaction;
import org.tp.tcdex.reaction.ElementReactionModule;
import org.tp.tcdex.reaction.ReactionContext;
import org.tp.tcdex.reaction.ReactionEffects;

/**
 * 护盾类反应模块。
 */
public class ShieldReactionModule implements ElementReactionModule {

    private final ElementReaction reaction;

    public ShieldReactionModule(ElementReaction reaction) {
        this.reaction = reaction;
    }

    @Override
    public ElementReaction getReaction() {
        return reaction;
    }

    @Override
    public void onTrigger(ReactionContext context) {
        ElementReaction effective = context.getReaction();
        LivingEntity receiver = context.getSource() != null ? context.getSource() : context.getTarget();
        int amplifier = Math.max(0, (int) effective.getIntensity() - 1);
        receiver.addEffect(new MobEffectInstance(MobEffects.ABSORPTION, effective.getDuration(), amplifier, false, true));
        ReactionEffects.spawnParticles(receiver, effective.getAuraElement().getParticle());
        receiver.level().playSound(null, receiver.getX(), receiver.getY(), receiver.getZ(),
                SoundEvents.SHIELD_BLOCK, SoundSource.PLAYERS, 0.8F, 1.2F);

        // 虚空结晶（虚空+落星）的「重力坍缩聚怪」特色效果（审计 #19：旧实现放在
        // CONTROL 模块里因反应类型是 SHIELD 而永不执行；这是全代码库唯一的聚怪实现）。
        if (isSinkstarVoid(effective)) {
            ReactionEffects.pullEntities(context.getTarget(),
                    effective.getRadius() > 0 ? effective.getRadius() : 3.0f,
                    effective.getIntensity() > 0 ? effective.getIntensity() : 1.0f);
        }
    }

    /** 虚空结晶（虚空+落星，任一侧为附着） */
    private static boolean isSinkstarVoid(ElementReaction reaction) {
        Element aura = reaction.getAuraElement();
        Element trigger = reaction.getTriggerElement();
        return (Elements.SINKSTAR.equals(aura) && Elements.VOID.equals(trigger))
                || (Elements.VOID.equals(aura) && Elements.SINKSTAR.equals(trigger));
    }
}
