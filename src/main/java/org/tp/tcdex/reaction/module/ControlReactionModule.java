package org.tp.tcdex.reaction.module;

import net.minecraft.sounds.SoundEvents;
import net.minecraft.sounds.SoundSource;
import net.minecraft.world.effect.MobEffectInstance;
import net.minecraft.world.effect.MobEffects;
import net.minecraft.world.entity.LivingEntity;
import net.minecraft.world.entity.Mob;
import org.tp.tcdex.element.Element;
import org.tp.tcdex.reaction.ElementReaction;
import org.tp.tcdex.reaction.ElementReactionModule;
import org.tp.tcdex.reaction.ReactionContext;
import org.tp.tcdex.reaction.ReactionEffects;
import org.tp.tcdex.element.Elements;

/**
 * 控制类反应模块。
 */
public class ControlReactionModule implements ElementReactionModule {

    private final ElementReaction reaction;

    public ControlReactionModule(ElementReaction reaction) {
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
        // 减速/虚弱强度：内置 CONTROL 反应（冻结/极致冰流等）依赖高强度定身语义，
        // 以 6 为保底；intensity 可在此基础上继续增强（旧实现完全忽略 intensity，
        // 见审计 #36）。
        int slowAmp = Math.max(6, Math.round(effective.getIntensity()));
        target.addEffect(new MobEffectInstance(MobEffects.MOVEMENT_SLOWDOWN, duration, slowAmp, false, true));
        target.addEffect(new MobEffectInstance(MobEffects.WEAKNESS, duration, Math.max(3, slowAmp - 3), false, true));

        if (target instanceof Mob mob) {
            mob.getNavigation().stop();
            mob.setTarget(null);
        }
        target.setDeltaMovement(0, 0, 0);
        target.hurtMarked = true;

        Element aura = effective.getAuraElement();
        Element trigger = effective.getTriggerElement();

        // 沉霜镇压（落星+冰影）：重力压制——跳不动（JUMP amplifier 为负）。
        // 注意：sinkstarVoid（落星+虚空聚怪）与 voidMistflow（虚空+罡流致盲）
        // 不在本模块——那两对注册为 SHIELD/DIFFUSION，效果实现在
        // ShieldReactionModule / DiffusionReactionModule（审计 #19 清理了死分支）。
        boolean sinkstarStasis = (Elements.SINKSTAR.equals(aura) && Elements.STASIS.equals(trigger))
                || (Elements.STASIS.equals(aura) && Elements.SINKSTAR.equals(trigger));

        if (sinkstarStasis) {
            target.addEffect(new MobEffectInstance(MobEffects.JUMP, duration, -10, false, true));
        }

        ReactionEffects.spawnParticles(target, effective.getAuraElement().getParticle());
        target.level().playSound(null, target.getX(), target.getY(), target.getZ(),
                SoundEvents.GENERIC_EXTINGUISH_FIRE, SoundSource.HOSTILE, 0.8F, 1.2F);
    }
}
