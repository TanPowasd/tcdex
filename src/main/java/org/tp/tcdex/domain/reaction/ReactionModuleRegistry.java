package org.tp.tcdex.domain.reaction;

import net.minecraft.sounds.SoundEvents;
import net.minecraft.sounds.SoundSource;
import net.minecraft.world.effect.MobEffectInstance;
import net.minecraft.world.effect.MobEffects;
import net.minecraft.world.entity.LivingEntity;
import net.minecraft.world.entity.Mob;
import net.minecraft.world.entity.player.Player;
import net.minecraft.world.level.Level;
import org.tp.tcdex.api.element.Element;
import org.tp.tcdex.api.element.Elements;
import org.tp.tcdex.api.reaction.ElementReaction;
import org.tp.tcdex.api.reaction.ReactionType;
import org.tp.tcdex.domain.damage.DamageHelper;
import org.tp.tcdex.state.entity.ElementalEntityAccess;

import javax.annotation.Nullable;
import java.util.List;
import java.util.Map;
import java.util.concurrent.ConcurrentHashMap;
import java.util.concurrent.CopyOnWriteArrayList;

/**
 * 元素反应模块注册中心与全部 11 种内置反应类型执行实现。
 */
public final class ReactionModuleRegistry {

    private static final Map<Element, Map<Element, CopyOnWriteArrayList<ReactionModule>>> MODULES =
            new ConcurrentHashMap<>();

    private ReactionModuleRegistry() {
    }

    public static void register(ReactionModule module) {
        if (module == null || module.reaction() == null) {
            return;
        }
        Element aura = module.reaction().auraElement();
        Element trigger = module.reaction().triggerElement();
        MODULES.computeIfAbsent(aura, k -> new ConcurrentHashMap<>())
                .computeIfAbsent(trigger, k -> new CopyOnWriteArrayList<>())
                .add(module);
    }

    @Nullable
    public static ReactionModule find(@Nullable Element aura, @Nullable Element trigger, @Nullable ReactionType type) {
        if (aura == null || trigger == null || type == null) {
            return null;
        }
        Map<Element, CopyOnWriteArrayList<ReactionModule>> byTrigger = MODULES.get(aura);
        if (byTrigger == null) {
            return null;
        }
        List<ReactionModule> list = byTrigger.get(trigger);
        if (list == null) {
            return null;
        }
        for (ReactionModule module : list) {
            if (module.reaction().type() == type) {
                return module;
            }
        }
        return null;
    }

    public static void ensure(ElementReaction reaction) {
        if (reaction != null && find(reaction.auraElement(), reaction.triggerElement(), reaction.type()) == null) {
            register(createBuiltIn(reaction));
        }
    }

    @Nullable
    public static ReactionModule getOrCreate(@Nullable ElementReaction reaction) {
        if (reaction == null) {
            return null;
        }
        ReactionModule existing = find(reaction.auraElement(), reaction.triggerElement(), reaction.type());
        return existing != null ? existing : createBuiltIn(reaction);
    }

    public static void unregister(ElementReaction reaction) {
        if (reaction == null) {
            return;
        }
        Map<Element, CopyOnWriteArrayList<ReactionModule>> byTrigger = MODULES.get(reaction.auraElement());
        if (byTrigger == null) {
            return;
        }
        CopyOnWriteArrayList<ReactionModule> list = byTrigger.get(reaction.triggerElement());
        if (list == null) {
            return;
        }
        list.removeIf(m -> m.reaction().type() == reaction.type());
        if (list.isEmpty()) {
            byTrigger.remove(reaction.triggerElement());
            if (byTrigger.isEmpty()) {
                MODULES.remove(reaction.auraElement());
            }
        }
    }

    public static ReactionModule createBuiltIn(ElementReaction base) {
        return switch (base.type()) {
            case DAMAGE -> new BuiltInModule(base, ctx -> {
                ElementReaction r = ctx.reaction();
                LivingEntity target = ctx.target();
                LivingEntity source = ctx.source();
                float damage = r.damage() > 0 ? r.damage() : 4.0f;
                if (source instanceof Player player) {
                    damage *= ReactionPlayerBridge.get().affinityReactionDamageMult(
                            player, r.auraElement(), r.triggerElement());
                }
                DamageHelper.derivedElementDamage(target, source, r.auraElement(), damage);
                DamageHelper.derivedElementDamageAround(target, source, r.auraElement(), damage * 0.5f, r.radius());
                DamageHelper.spawnParticles(target, r.auraElement().particle());
                target.level().playSound(null, target.getX(), target.getY(), target.getZ(),
                        SoundEvents.GENERIC_EXPLODE, SoundSource.HOSTILE, 0.8F, 1.4F);
            });

            case CONTROL -> new BuiltInModule(base, ctx -> {
                ElementReaction r = ctx.reaction();
                LivingEntity target = ctx.target();
                int duration = r.duration();
                int slowAmp = Math.max(6, Math.round(r.intensity()));
                target.addEffect(new MobEffectInstance(MobEffects.MOVEMENT_SLOWDOWN, duration, slowAmp, false, true));
                target.addEffect(new MobEffectInstance(MobEffects.WEAKNESS, duration, Math.max(3, slowAmp - 3), false, true));
                if (target instanceof Mob mob) {
                    mob.getNavigation().stop();
                    mob.setTarget(null);
                }
                target.setDeltaMovement(0, 0, 0);
                target.hurtMarked = true;
                if (isPair(r, Elements.SINKSTAR, Elements.STASIS)) {
                    target.addEffect(new MobEffectInstance(MobEffects.JUMP, duration, -10, false, true));
                }
                DamageHelper.spawnParticles(target, r.auraElement().particle());
                target.level().playSound(null, target.getX(), target.getY(), target.getZ(),
                        SoundEvents.GENERIC_EXTINGUISH_FIRE, SoundSource.HOSTILE, 0.8F, 1.2F);
            });

            case DIFFUSION -> new BuiltInModule(base, ctx -> {
                ElementReaction r = ctx.reaction();
                LivingEntity target = ctx.target();
                Level level = ctx.level();
                float radius = r.radius() > 0 ? r.radius() : 3.0f;
                float stacks = Math.max(1.0f, r.auraElement().stacksPerHit());
                int duration = r.duration() > 0 ? r.duration() : 100;
                boolean blind = isPair(r, Elements.VOID, Elements.MISTFLOW);
                for (LivingEntity entity : level.getEntitiesOfClass(LivingEntity.class,
                        target.getBoundingBox().inflate(radius),
                        e -> e != target && e != ctx.source() && e.isAlive() && !(e instanceof Player))) {
                    ElementalEntityAccess.of(entity).addElementState(r.auraElement(), stacks, duration);
                    if (blind) {
                        entity.addEffect(new MobEffectInstance(MobEffects.BLINDNESS, duration, 0, false, true));
                    }
                }
                DamageHelper.spawnParticles(target, r.auraElement().particle());
                level.playSound(null, target.getX(), target.getY(), target.getZ(),
                        SoundEvents.FIREWORK_ROCKET_LAUNCH, SoundSource.HOSTILE, 0.6F, 1.4F);
            });

            case SHIELD -> new BuiltInModule(base, ctx -> {
                ElementReaction r = ctx.reaction();
                LivingEntity receiver = ctx.source() != null ? ctx.source() : ctx.target();
                int amplifier = Math.max(0, (int) r.intensity() - 1);
                receiver.addEffect(new MobEffectInstance(MobEffects.ABSORPTION, r.duration(), amplifier, false, true));
                DamageHelper.spawnParticles(receiver, r.auraElement().particle());
                receiver.level().playSound(null, receiver.getX(), receiver.getY(), receiver.getZ(),
                        SoundEvents.SHIELD_BLOCK, SoundSource.PLAYERS, 0.8F, 1.2F);
                if (isPair(r, Elements.SINKSTAR, Elements.VOID)) {
                    DamageHelper.pullEntities(ctx.target(),
                            r.radius() > 0 ? r.radius() : 3.0f,
                            r.intensity() > 0 ? r.intensity() : 1.0f);
                }
            });

            case AMPLIFY -> new BuiltInModule(base, ctx -> {
                ElementReaction r = ctx.reaction();
                LivingEntity source = ctx.source();
                if (source != null) {
                    int amplifier = Math.max(0, (int) r.intensity() - 1);
                    source.addEffect(new MobEffectInstance(MobEffects.DAMAGE_BOOST, r.duration(), amplifier, false, true));
                }
                LivingEntity target = ctx.target();
                DamageHelper.spawnParticles(target, r.auraElement().particle());
                target.level().playSound(null, target.getX(), target.getY(), target.getZ(),
                        SoundEvents.BEACON_ACTIVATE, SoundSource.PLAYERS, 0.7F, 1.2F);
            });

            case LEECH -> new BuiltInModule(base, ctx -> {
                ElementReaction r = ctx.reaction();
                LivingEntity target = ctx.target();
                LivingEntity source = ctx.source();
                float damage = r.damage() > 0 ? r.damage() : 4.0f;
                DamageHelper.derivedElementDamage(target, source, r.auraElement(), damage);
                if (source != null && source.isAlive()) {
                    float ratio = r.intensity() > 0 ? r.intensity() : 1.0f;
                    source.heal(Math.max(0.0f, damage * ratio * 0.5f));
                }
                DamageHelper.spawnParticles(target, r.auraElement().particle());
                target.level().playSound(null, target.getX(), target.getY(), target.getZ(),
                        SoundEvents.PLAYER_LEVELUP, SoundSource.PLAYERS, 0.5F, 1.4F);
            });

            case NOVA -> new BuiltInModule(base, ctx -> {
                ElementReaction r = ctx.reaction();
                LivingEntity target = ctx.target();
                LivingEntity source = ctx.source();
                float damage = r.damage() > 0 ? r.damage() : 6.0f;
                float radius = r.radius() > 0 ? r.radius() : 3.0f;
                float push = 0.35f + r.intensity() * 0.1f;
                DamageHelper.derivedElementDamage(target, source, r.auraElement(), damage);
                DamageHelper.derivedElementDamageAround(target, source, r.auraElement(), damage * 0.6f, radius);
                DamageHelper.pushEntities(target, radius, push);
                DamageHelper.spawnParticles(target, r.auraElement().particle());
                ctx.level().playSound(null, target.getX(), target.getY(), target.getZ(),
                        SoundEvents.GENERIC_EXPLODE, SoundSource.HOSTILE, 0.9F, 1.4F);
            });

            case CURSE -> new BuiltInModule(base, ctx -> {
                ElementReaction r = ctx.reaction();
                LivingEntity target = ctx.target();
                int duration = r.duration();
                int amplifier = Math.max(0, (int) r.intensity() - 1);
                target.addEffect(new MobEffectInstance(MobEffects.WEAKNESS, duration, amplifier, false, true));
                target.addEffect(new MobEffectInstance(MobEffects.MOVEMENT_SLOWDOWN, duration, amplifier, false, true));
                if (r.intensity() >= 3) {
                    target.addEffect(new MobEffectInstance(MobEffects.POISON, Math.max(1, duration / 2), 0, false, true));
                }
                if (r.radius() > 0) {
                    int spreadAmp = Math.max(0, amplifier - 1);
                    for (LivingEntity entity : ctx.level().getEntitiesOfClass(LivingEntity.class,
                            target.getBoundingBox().inflate(r.radius()),
                            e -> e != target && e != ctx.source() && e.isAlive() && !(e instanceof Player))) {
                        entity.addEffect(new MobEffectInstance(MobEffects.WEAKNESS, duration, spreadAmp, false, true));
                        entity.addEffect(new MobEffectInstance(MobEffects.MOVEMENT_SLOWDOWN, duration, spreadAmp, false, true));
                    }
                }
                DamageHelper.spawnParticles(target, r.auraElement().particle());
                target.level().playSound(null, target.getX(), target.getY(), target.getZ(),
                        SoundEvents.GENERIC_EXTINGUISH_FIRE, SoundSource.HOSTILE, 0.6F, 1.0F);
            });

            case BUFF -> new BuiltInModule(base, ctx -> {
                ElementReaction r = ctx.reaction();
                LivingEntity receiver = ctx.source() != null ? ctx.source() : ctx.target();
                int duration = r.duration();
                int amplifier = Math.max(0, (int) r.intensity() - 1);
                receiver.addEffect(new MobEffectInstance(MobEffects.DAMAGE_BOOST, duration, amplifier, false, true));
                if (r.intensity() >= 2) {
                    receiver.addEffect(new MobEffectInstance(MobEffects.MOVEMENT_SPEED, duration, amplifier, false, true));
                }
                if (r.intensity() >= 3) {
                    receiver.addEffect(new MobEffectInstance(MobEffects.ABSORPTION, duration, amplifier, false, true));
                }
                DamageHelper.spawnParticles(receiver, r.auraElement().particle());
                receiver.level().playSound(null, receiver.getX(), receiver.getY(), receiver.getZ(),
                        SoundEvents.BEACON_POWER_SELECT, SoundSource.PLAYERS, 0.7F, 1.3F);
            });

            case PURIFY -> new BuiltInModule(base, ctx -> {
                ElementReaction r = ctx.reaction();
                LivingEntity receiver = ctx.source() != null ? ctx.source() : ctx.target();
                int duration = Math.max(40, r.duration());
                receiver.removeEffect(MobEffects.POISON);
                receiver.removeEffect(MobEffects.WEAKNESS);
                receiver.removeEffect(MobEffects.MOVEMENT_SLOWDOWN);
                receiver.removeEffect(MobEffects.HUNGER);
                receiver.removeEffect(MobEffects.BLINDNESS);
                receiver.removeEffect(MobEffects.WITHER);
                receiver.removeEffect(MobEffects.CONFUSION);
                receiver.removeEffect(MobEffects.DIG_SLOWDOWN);
                int amplifier = Math.max(0, (int) r.intensity() - 1);
                receiver.addEffect(new MobEffectInstance(MobEffects.DAMAGE_RESISTANCE, duration, amplifier, false, true));
                DamageHelper.spawnParticles(receiver, r.auraElement().particle());
                receiver.level().playSound(null, receiver.getX(), receiver.getY(), receiver.getZ(),
                        SoundEvents.FIREWORK_ROCKET_LAUNCH, SoundSource.PLAYERS, 0.6F, 1.3F);
            });

            case VITALITY -> new BuiltInModule(base, ctx -> {
                ElementReaction r = ctx.reaction();
                LivingEntity receiver = ctx.source() != null ? ctx.source() : ctx.target();
                float heal = r.damage() > 0 ? r.damage() : 4.0f;
                if (receiver.isAlive()) {
                    receiver.heal(heal);
                }
                int amplifier = Math.max(0, (int) r.intensity() - 1);
                receiver.addEffect(new MobEffectInstance(MobEffects.REGENERATION,
                        Math.max(1, r.duration()), amplifier, false, true));
                DamageHelper.spawnParticles(receiver, r.auraElement().particle());
                receiver.level().playSound(null, receiver.getX(), receiver.getY(), receiver.getZ(),
                        SoundEvents.PLAYER_LEVELUP, SoundSource.PLAYERS, 0.5F, 1.5F);
            });
        };
    }

    private static boolean isPair(ElementReaction r, Element a, Element b) {
        return (a.equals(r.auraElement()) && b.equals(r.triggerElement()))
                || (b.equals(r.auraElement()) && a.equals(r.triggerElement()));
    }

    @FunctionalInterface
    private interface Action {
        void execute(ReactionContext context);
    }

    private record BuiltInModule(ElementReaction reaction, Action action) implements ReactionModule {
        @Override
        public void onTrigger(ReactionContext context) {
            action.execute(context);
        }
    }
}
