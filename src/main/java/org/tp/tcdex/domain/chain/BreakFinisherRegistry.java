package org.tp.tcdex.domain.chain;

import net.minecraft.core.particles.ParticleTypes;
import net.minecraft.core.particles.SimpleParticleType;
import net.minecraft.server.level.ServerLevel;
import net.minecraft.sounds.SoundEvent;
import net.minecraft.sounds.SoundEvents;
import net.minecraft.sounds.SoundSource;
import net.minecraft.world.effect.MobEffectInstance;
import net.minecraft.world.effect.MobEffects;
import net.minecraft.world.entity.LivingEntity;
import net.minecraft.world.entity.player.Player;
import net.minecraft.world.level.Level;
import net.minecraft.world.phys.AABB;
import net.minecraft.world.phys.Vec3;
import org.tp.tcdex.api.chain.BreakFinisher;
import org.tp.tcdex.api.element.Element;
import org.tp.tcdex.api.element.Elements;
import org.tp.tcdex.domain.damage.DamageHelper;
import org.tp.tcdex.domain.damage.TcdexDamageSources;
import org.tp.tcdex.state.entity.ElementalEntityAccess;

import javax.annotation.Nullable;
import java.util.Comparator;
import java.util.LinkedHashSet;
import java.util.List;
import java.util.Map;
import java.util.Optional;
import java.util.Set;
import java.util.concurrent.ConcurrentHashMap;
import java.util.concurrent.CopyOnWriteArrayList;

/**
 * 破绽类型化命定终结技注册表（全 11 元素完备覆盖 + 链组合终结覆盖 + 无来源回落形态）。
 */
public final class BreakFinisherRegistry {

    private static final float FINISHER_AREA_RADIUS = 3.8f;
    private static final float FINISHER_BONUS_DAMAGE = 6.5f;

    private record ChainFinisherEntry(Set<Element> required, BreakFinisher finisher, String name, int priority) {}

    private static final Map<Optional<Element>, BreakFinisher> FINISHERS = new ConcurrentHashMap<>();
    private static final Map<Optional<Element>, String> NAMES = new ConcurrentHashMap<>();
    private static final List<ChainFinisherEntry> CHAIN_FINISHERS = new CopyOnWriteArrayList<>();

    private static volatile BreakFinisher fallback = new BreakFinisher() {
        @Override
        public void execute(ServerLevel level, Player player, LivingEntity target, List<Element> elements) {
            if (elements.isEmpty()) {
                return;
            }
            Element element = elements.get(0);
            DamageHelper.hurtAndResetIFrames(target, TcdexDamageSources.derivedElement(player, element), 5.0f);
            burst(level, target, element, ParticleTypes.FIREWORK, 20);
            play(level, target, SoundEvents.AMETHYST_BLOCK_CHIME, 1.2f);
        }

        @Override
        public String displayName() {
            return "命定终结";
        }
    };

    static {
        registerDefaults();
    }

    private BreakFinisherRegistry() {
    }

    public static void register(@Nullable Element breakSource, BreakFinisher finisher) {
        if (finisher == null) {
            return;
        }
        Optional<Element> key = Optional.ofNullable(breakSource);
        FINISHERS.put(key, finisher);
        if (finisher.displayName() != null) {
            NAMES.put(key, finisher.displayName());
        }
    }

    public static void register(@Nullable Element breakSource, BreakFinisher finisher, String name) {
        if (finisher == null) {
            return;
        }
        Optional<Element> key = Optional.ofNullable(breakSource);
        FINISHERS.put(key, finisher);
        if (name != null) {
            NAMES.put(key, name);
        }
    }

    public static void unregister(@Nullable Element breakSource) {
        Optional<Element> key = Optional.ofNullable(breakSource);
        FINISHERS.remove(key);
        NAMES.remove(key);
    }

    public static void reloadDefaults() {
        FINISHERS.clear();
        NAMES.clear();
        CHAIN_FINISHERS.clear();
        registerDefaults();
    }

    public static void registerChainFinisher(List<Element> required, BreakFinisher finisher, String name, int priority) {
        if (required == null || required.isEmpty() || finisher == null) {
            return;
        }
        CHAIN_FINISHERS.add(new ChainFinisherEntry(new LinkedHashSet<>(required), finisher, name, priority));
        CHAIN_FINISHERS.sort(Comparator.comparingInt(ChainFinisherEntry::priority).reversed());
    }

    public static void setFallback(BreakFinisher finisher) {
        if (finisher != null) {
            fallback = finisher;
        }
    }

    @Nullable
    public static BreakFinisher get(@Nullable Element breakSource) {
        return FINISHERS.get(Optional.ofNullable(breakSource));
    }

    public static String finisherName(@Nullable Element breakSource) {
        return finisherName(breakSource, List.of());
    }

    public static String finisherName(@Nullable Element breakSource, @Nullable List<Element> elements) {
        if (elements != null) {
            for (ChainFinisherEntry entry : CHAIN_FINISHERS) {
                if (entry.required().stream().allMatch(elements::contains)) {
                    return entry.name();
                }
            }
        }
        String mapped = NAMES.get(Optional.ofNullable(breakSource));
        if (mapped != null) {
            return mapped;
        }
        String fbName = fallback.displayName();
        return fbName != null ? fbName : "命定终结";
    }

    public static void execute(Level level, Player player, LivingEntity target,
                               List<Element> elements, @Nullable Element breakSource) {
        if (level.isClientSide || !(level instanceof ServerLevel serverLevel)) {
            return;
        }
        BreakFinisher resolved = resolve(elements, breakSource);
        if (resolved != null) {
            resolved.execute(serverLevel, player, target, elements);
        }
    }

    private static BreakFinisher resolve(List<Element> elements, @Nullable Element breakSource) {
        for (ChainFinisherEntry entry : CHAIN_FINISHERS) {
            if (entry.required().stream().allMatch(elements::contains)) {
                return entry.finisher();
            }
        }
        BreakFinisher bySource = FINISHERS.get(Optional.ofNullable(breakSource));
        return bySource != null ? bySource : fallback;
    }

    private static void registerDefaults() {
        register(Elements.SOLAR, (level, player, target, elements) -> {
            target.setSecondsOnFire(5);
            hurtTarget(player, target, Elements.SOLAR, FINISHER_BONUS_DAMAGE);
            hurtArea(level, player, target, Elements.SOLAR, FINISHER_BONUS_DAMAGE * 0.55f);
            for (LivingEntity near : areaTargets(level, target)) {
                near.setSecondsOnFire(3);
            }
            burst(level, target, Elements.SOLAR, ParticleTypes.FLAME, 40);
            play(level, target, SoundEvents.BLAZE_SHOOT, 1.4f);
        }, "燃尽终结");

        register(Elements.ARC, (level, player, target, elements) -> {
            hurtTarget(player, target, Elements.ARC, FINISHER_BONUS_DAMAGE);
            int jumps = 0;
            for (LivingEntity near : areaTargets(level, target)) {
                if (jumps >= 4) {
                    break;
                }
                jumps++;
                DamageHelper.hurtAndResetIFrames(near,
                        TcdexDamageSources.derivedElement(player, Elements.ARC), FINISHER_BONUS_DAMAGE * 0.65f);
                near.addEffect(new MobEffectInstance(MobEffects.BLINDNESS, 40, 0, false, true));
                level.sendParticles(ParticleTypes.ELECTRIC_SPARK,
                        near.getX(), near.getY() + 1, near.getZ(), 12, 0.3, 0.5, 0.3, 0.05);
            }
            burst(level, target, Elements.ARC, ParticleTypes.ELECTRIC_SPARK, 30);
            play(level, target, SoundEvents.LIGHTNING_BOLT_IMPACT, 1.2f);
        }, "过载终结");

        register(Elements.VOID, (level, player, target, elements) -> {
            float volatileDamage = Math.max(5.0f, target.getMaxHealth() * 0.10f);
            hurtTarget(player, target, Elements.VOID, volatileDamage);
            for (LivingEntity near : areaTargets(level, target)) {
                DamageHelper.hurtAndResetIFrames(near,
                        TcdexDamageSources.derivedElement(player, Elements.VOID), volatileDamage * 0.5f);
                near.addEffect(new MobEffectInstance(MobEffects.WEAKNESS, 100, 1, false, true));
            }
            burst(level, target, Elements.VOID, ParticleTypes.PORTAL, 40);
            play(level, target, SoundEvents.WITHER_HURT, 0.8f);
        }, "湮灭终结");

        register(Elements.STASIS, (level, player, target, elements) -> {
            hurtTarget(player, target, Elements.STASIS, FINISHER_BONUS_DAMAGE * 1.3f);
            for (LivingEntity near : areaTargets(level, target)) {
                near.addEffect(new MobEffectInstance(MobEffects.MOVEMENT_SLOWDOWN, 100, 3, false, true));
            }
            level.sendParticles(ParticleTypes.ITEM_SNOWBALL,
                    target.getX(), target.getY() + 1, target.getZ(), 30, 0.5, 0.6, 0.5, 0.15);
            play(level, target, SoundEvents.GLASS_BREAK, 0.9f);
        }, "碎裂终结");

        register(Elements.STRAND, (level, player, target, elements) -> {
            hurtTarget(player, target, Elements.STRAND, FINISHER_BONUS_DAMAGE);
            target.addEffect(new MobEffectInstance(MobEffects.LEVITATION, 30, 1, false, true));
            for (LivingEntity near : areaTargets(level, target)) {
                near.addEffect(new MobEffectInstance(MobEffects.LEVITATION, 25, 0, false, true));
                near.addEffect(new MobEffectInstance(MobEffects.WEAKNESS, 80, 1, false, true));
            }
            burst(level, target, Elements.STRAND, ParticleTypes.END_ROD, 24);
            play(level, target, SoundEvents.WEEPING_VINES_BREAK, 1.3f);
        }, "绞断终结");

        register(Elements.MOON, (level, player, target, elements) -> {
            hurtTarget(player, target, Elements.MOON, FINISHER_BONUS_DAMAGE * 1.25f);
            for (LivingEntity near : areaTargets(level, target)) {
                near.addEffect(new MobEffectInstance(MobEffects.DARKNESS, 60, 0, false, true));
                DamageHelper.hurtAndResetIFrames(near,
                        TcdexDamageSources.derivedElement(player, Elements.MOON), FINISHER_BONUS_DAMAGE * 0.45f);
            }
            level.sendParticles(ParticleTypes.SQUID_INK,
                    target.getX(), target.getY() + 1, target.getZ(), 36, 0.6, 0.7, 0.6, 0.02);
            play(level, target, SoundEvents.WARDEN_SONIC_CHARGE, 1.1f);
        }, "月蚀终结");

        register(Elements.MISTFLOW, (level, player, target, elements) -> {
            hurtTarget(player, target, Elements.MISTFLOW, FINISHER_BONUS_DAMAGE * 1.15f);
            Vec3 center = target.position();
            for (LivingEntity near : areaTargets(level, target)) {
                Vec3 pull = center.subtract(near.position());
                if (pull.lengthSqr() > 0.05) {
                    near.setDeltaMovement(near.getDeltaMovement().add(pull.normalize().scale(0.45)).add(0.0, 0.25, 0.0));
                }
                DamageHelper.hurtAndResetIFrames(near,
                        TcdexDamageSources.derivedElement(player, Elements.MISTFLOW), FINISHER_BONUS_DAMAGE * 0.55f);
            }
            burst(level, target, Elements.MISTFLOW, ParticleTypes.CLOUD, 32);
            play(level, target, SoundEvents.PLAYER_ATTACK_SWEEP, 1.3f);
        }, "飓风撕裂终结");

        register(Elements.TIDE, (level, player, target, elements) -> {
            hurtTarget(player, target, Elements.TIDE, FINISHER_BONUS_DAMAGE * 1.2f);
            ElementalEntityAccess.of(target).addElementState(Elements.TIDE, 3.0f, 120);
            for (LivingEntity near : areaTargets(level, target)) {
                ElementalEntityAccess.of(near).addElementState(Elements.TIDE, 2.0f, 100);
                near.addEffect(new MobEffectInstance(MobEffects.MOVEMENT_SLOWDOWN, 70, 1, false, true));
                DamageHelper.hurtAndResetIFrames(near,
                        TcdexDamageSources.derivedElement(player, Elements.TIDE), FINISHER_BONUS_DAMAGE * 0.5f);
            }
            burst(level, target, Elements.TIDE, ParticleTypes.SPLASH, 36);
            play(level, target, SoundEvents.TRIDENT_RETURN, 0.9f);
        }, "渊潮吞没终结");

        register(Elements.SINKSTAR, (level, player, target, elements) -> {
            hurtTarget(player, target, Elements.SINKSTAR, FINISHER_BONUS_DAMAGE * 1.35f);
            target.addEffect(new MobEffectInstance(MobEffects.WEAKNESS, 120, 1, false, true));
            hurtArea(level, player, target, Elements.SINKSTAR, FINISHER_BONUS_DAMAGE * 0.65f);
            burst(level, target, Elements.SINKSTAR, ParticleTypes.CAMPFIRE_COSY_SMOKE, 26);
            play(level, target, SoundEvents.ANVIL_LAND, 0.8f);
        }, "陨星镇压终结");

        register(Elements.PRISM, (level, player, target, elements) -> {
            hurtTarget(player, target, Elements.PRISM, FINISHER_BONUS_DAMAGE * 1.5f);
            hurtArea(level, player, target, Elements.PRISM, FINISHER_BONUS_DAMAGE * 0.7f);
            level.sendParticles(ParticleTypes.FLASH, target.getX(), target.getY() + 1.0, target.getZ(), 1, 0, 0, 0, 0);
            burst(level, target, Elements.PRISM, ParticleTypes.END_ROD, 36);
            play(level, target, SoundEvents.BEACON_ACTIVATE, 1.5f);
        }, "万象折射终结");

        register(Elements.KINETIC, (level, player, target, elements) -> {
            target.addEffect(new MobEffectInstance(MobEffects.DAMAGE_RESISTANCE, 100, -2, false, true));
            target.addEffect(new MobEffectInstance(MobEffects.MOVEMENT_SLOWDOWN, 40, 1, false, true));
            level.sendParticles(ParticleTypes.CRIT,
                    target.getX(), target.getY() + 1, target.getZ(), 24, 0.4, 0.6, 0.4, 0.2);
            play(level, target, SoundEvents.SHIELD_BREAK, 0.9f);
        }, "防御崩坏终结");
    }

    private static void hurtArea(ServerLevel level, Player player, LivingEntity target, Element element, float damage) {
        for (LivingEntity near : areaTargets(level, target)) {
            DamageHelper.hurtAndResetIFrames(near, TcdexDamageSources.derivedElement(player, element), damage);
        }
    }

    private static void hurtTarget(Player player, LivingEntity target, Element element, float damage) {
        DamageHelper.hurtAndResetIFrames(target, TcdexDamageSources.derivedElement(player, element), damage);
    }

    private static List<LivingEntity> areaTargets(ServerLevel level, LivingEntity center) {
        AABB box = center.getBoundingBox().inflate(FINISHER_AREA_RADIUS);
        return level.getEntitiesOfClass(LivingEntity.class, box,
                e -> e != center && e.isAlive() && !(e instanceof Player));
    }

    private static void burst(ServerLevel level, LivingEntity center, Element element,
                              SimpleParticleType fallbackParticle, int count) {
        level.sendParticles(element.particle(),
                center.getX(), center.getY() + 1, center.getZ(), count, 0.5, 0.6, 0.5, 0.12);
        level.sendParticles(fallbackParticle,
                center.getX(), center.getY() + 1, center.getZ(), count / 2, 0.4, 0.5, 0.4, 0.08);
    }

    private static void play(ServerLevel level, LivingEntity center, SoundEvent sound, float pitch) {
        level.playSound(null, center.getX(), center.getY(), center.getZ(),
                sound, SoundSource.PLAYERS, 0.9f, pitch);
    }
}
