package org.tp.tcdex.domain.chain;

import net.minecraft.core.particles.ParticleTypes;
import net.minecraft.network.chat.Component;
import net.minecraft.network.chat.TextColor;
import net.minecraft.server.level.ServerLevel;
import net.minecraft.world.effect.MobEffectInstance;
import net.minecraft.world.effect.MobEffects;
import net.minecraft.world.entity.LivingEntity;
import net.minecraft.world.entity.player.Player;
import net.minecraft.world.item.ItemStack;
import net.minecraft.world.phys.AABB;
import net.minecraft.world.phys.Vec3;
import net.minecraftforge.network.PacketDistributor;
import org.slf4j.Logger;
import org.slf4j.LoggerFactory;
import org.tp.tcdex.api.chain.ChainTriggerTime;
import org.tp.tcdex.api.chain.ChordArchetype;
import org.tp.tcdex.api.chain.ChordDescriptor;
import org.tp.tcdex.api.chain.ElementActionSource;
import org.tp.tcdex.api.chain.ElementActionType;
import org.tp.tcdex.api.chain.SignatureChord;
import org.tp.tcdex.api.chain.SignatureChordEffect;
import org.tp.tcdex.api.element.Element;
import org.tp.tcdex.api.element.Elements;
import org.tp.tcdex.domain.damage.DamageHelper;
import org.tp.tcdex.domain.damage.TcdexDamageSources;
import org.tp.tcdex.domain.progression.TranscendenceService;
import org.tp.tcdex.domain.reaction.ReactionEngine;
import org.tp.tcdex.domain.shield.PlayerOvershieldService;
import org.tp.tcdex.network.TcdexNetwork;
import org.tp.tcdex.network.packet.WorldFloatingTextPacket;
import org.tp.tcdex.state.entity.ElementalEntityAccess;
import org.tp.tcdex.state.world.LevelCombatWorld;

import javax.annotation.Nullable;
import java.util.Collections;
import java.util.Comparator;
import java.util.List;
import java.util.concurrent.CopyOnWriteArrayList;

/**
 * 签名和弦曲目（Signature Chords）与元素动作解析器线程安全注册表。
 */
public final class SignatureChordRegistry {

    private static final Logger LOGGER = LoggerFactory.getLogger(SignatureChordRegistry.class);

    private static final List<SignatureChord> CHORDS = new CopyOnWriteArrayList<>();
    private static final List<ElementActionSource> ACTION_SOURCES = new CopyOnWriteArrayList<>();

    static {
        registerDefaults();
    }

    private SignatureChordRegistry() {
    }

    public static void registerSignatureChord(SignatureChord chord) {
        if (chord == null) {
            return;
        }
        CHORDS.removeIf(existing -> existing.id().equals(chord.id()));
        CHORDS.add(chord);
        CHORDS.sort(Comparator.comparingInt(SignatureChord::priority).reversed());
    }

    public static void unregisterSignatureChord(String id) {
        if (id != null) {
            CHORDS.removeIf(existing -> existing.id().equals(id));
        }
    }

    public static List<SignatureChord> getAllSignatureChords() {
        return Collections.unmodifiableList(CHORDS);
    }

    public static void reloadDefaults() {
        CHORDS.clear();
        registerDefaults();
    }

    public static void registerElementActionSource(ElementActionSource source) {
        if (source != null) {
            ACTION_SOURCES.add(source);
        }
    }

    @Nullable
    public static ElementActionType resolveElementAction(
            Player player, ItemStack stack, @Nullable LivingEntity target, Element element
    ) {
        for (ElementActionSource source : ACTION_SOURCES) {
            try {
                ElementActionType type = source.resolve(player, stack, target, element);
                if (type != null) {
                    return type;
                }
            } catch (RuntimeException e) {
                LOGGER.warn("[连携] ElementActionSource 执行异常", e);
            }
        }
        return null;
    }

    /**
     * 触发所有匹配当前谱面的签名和弦效果，并返回优先级最高的有标题曲目以供 HUD 弹字反馈。
     */
    @Nullable
    public static SignatureChord triggerMatching(
            ServerLevel level,
            Vec3 center,
            Player triggerPlayer,
            List<Player> recipients,
            ChordDescriptor chord,
            ChainTriggerTime triggerTime,
            @Nullable LivingEntity focusTarget
    ) {
        SignatureChord featured = null;
        SignatureChord.Context context = new SignatureChord.Context(
                level, center, triggerPlayer, recipients, chord, triggerTime, focusTarget);

        for (SignatureChord entry : CHORDS) {
            try {
                if (!entry.matches(chord, triggerTime)) {
                    continue;
                }
                if (entry.handler() != null) {
                    entry.handler().onTrigger(context);
                }
                if (entry.effect() != null) {
                    applyDeclarativeEffect(context, entry.effect());
                }
                if (featured == null && !entry.displayName().isBlank()) {
                    featured = entry;
                }
            } catch (RuntimeException e) {
                LOGGER.error("[连携] 签名和弦 {} 执行异常", entry.id(), e);
            }
        }

        if (featured != null && (triggerTime == ChainTriggerTime.CHORD_RELEASE
                || triggerTime == ChainTriggerTime.FINISHER)) {
            int featuredRgb = featured.color() & 0x00FFFFFF;
            Component floating = Component.literal("♪ " + featured.displayName())
                    .withStyle(style -> style.withColor(TextColor.fromRgb(featuredRgb)));
            TcdexNetwork.sendToNear(
                    new PacketDistributor.TargetPoint(center.x, center.y + 1.6, center.z, 48.0, level.dimension()),
                    new WorldFloatingTextPacket(level.dimension(), center.x, center.y + 1.6, center.z, floating)
            );
        }
        return featured;
    }

    private static void applyDeclarativeEffect(SignatureChord.Context ctx, SignatureChordEffect effect) {
        ServerLevel level = ctx.level();
        Vec3 center = ctx.center();
        float radius = effect.radius() > 0.0f ? effect.radius() : 4.5f;
        AABB box = new AABB(center, center).inflate(radius);
        List<LivingEntity> enemies = level.getEntitiesOfClass(LivingEntity.class, box,
                e -> e.isAlive() && !(e instanceof Player));
        Element lead = ctx.chord().leadElement();
        Element coda = ctx.chord().codaElement();
        int duration = effect.durationTicks() > 0 ? effect.durationTicks() : 100;

        switch (effect.type()) {
            case DAMAGE, AMPLIFY -> {
                float dmg = Math.max(1.0f, effect.damage() * Math.max(0.5f, effect.intensity()));
                for (LivingEntity enemy : enemies) {
                    DamageHelper.hurtAndResetIFrames(enemy, TcdexDamageSources.derivedElement(ctx.triggerPlayer(), coda), dmg);
                    if (effect.triggerReactions()) {
                        ReactionEngine.tryTriggerReaction(enemy, coda, ctx.triggerPlayer());
                    }
                }
            }
            case VITALITY, LEECH -> {
                float healAmount = Math.max(2.0f, effect.damage() > 0.0f ? effect.damage() : 4.0f * effect.intensity());
                for (Player ally : ctx.recipients()) {
                    ally.heal(healAmount);
                }
            }
            case SHIELD -> {
                for (Player ally : ctx.recipients()) {
                    float max = PlayerOvershieldService.getMaxShield(ally);
                    if (max > 0.0f) {
                        PlayerOvershieldService.setShield(ally,
                                Math.min(max, PlayerOvershieldService.getShield(ally) + max * 0.25f * effect.intensity()));
                    }
                }
            }
            case BUFF, PURIFY -> {
                for (Player ally : ctx.recipients()) {
                    ally.addEffect(new MobEffectInstance(MobEffects.DAMAGE_BOOST, duration, 0, false, true));
                    ally.addEffect(new MobEffectInstance(MobEffects.MOVEMENT_SPEED, duration, 0, false, true));
                }
            }
            case CURSE -> {
                for (LivingEntity enemy : enemies) {
                    enemy.addEffect(new MobEffectInstance(MobEffects.WEAKNESS, duration, 0, false, true));
                    enemy.addEffect(new MobEffectInstance(MobEffects.MOVEMENT_SLOWDOWN, duration, 1, false, true));
                }
            }
            case CONTROL -> {
                for (LivingEntity enemy : enemies) {
                    Vec3 pull = center.subtract(enemy.position());
                    if (pull.lengthSqr() > 0.05) {
                        enemy.setDeltaMovement(enemy.getDeltaMovement().add(pull.normalize().scale(0.35 * effect.intensity())));
                    }
                    enemy.addEffect(new MobEffectInstance(MobEffects.MOVEMENT_SLOWDOWN, duration, 2, false, true));
                }
            }
            case DIFFUSION -> {
                for (LivingEntity enemy : enemies) {
                    for (Element el : ctx.chord().distinctElements()) {
                        ElementalEntityAccess.of(enemy).addElementState(el, 1.2f * effect.intensity(), duration);
                    }
                    if (effect.triggerReactions()) {
                        ReactionEngine.tryTriggerReaction(enemy, coda, ctx.triggerPlayer());
                    }
                }
            }
            case NOVA -> ChainAreaService.spawnField(
                    level, center, LevelCombatWorld.ChainFieldKind.ELEMENTAL_STORM,
                    ctx.chord().distinctElements(), Math.max(0.5f, effect.intensity()), 1.0f);
            default -> {
                if (effect.damage() > 0.0f) {
                    for (LivingEntity enemy : enemies) {
                        DamageHelper.hurtAndResetIFrames(enemy,
                                TcdexDamageSources.derivedElement(ctx.triggerPlayer(), lead), effect.damage());
                    }
                }
            }
        }
    }

    private static void registerDefaults() {
        registerSignatureChord(SignatureChord.builder("solar_tide_fugue")
                .displayName("蒸腾赋格 · 烈阳潮涌")
                .color(0xFFFF8844)
                .priority(20)
                .containsElements(List.of(Elements.SOLAR, Elements.TIDE))
                .triggers(ChainTriggerTime.CHORD_RELEASE, ChainTriggerTime.FINISHER)
                .handler(ctx -> {
                    AABB box = new AABB(ctx.center(), ctx.center()).inflate(5.0);
                    for (LivingEntity enemy : ctx.level().getEntitiesOfClass(LivingEntity.class, box,
                            e -> e.isAlive() && !(e instanceof Player))) {
                        DamageHelper.hurtAndResetIFrames(enemy,
                                TcdexDamageSources.derivedElement(ctx.triggerPlayer(), Elements.SOLAR), 4.5f);
                        enemy.setSecondsOnFire(4);
                    }
                    for (Player ally : ctx.recipients()) {
                        ally.addEffect(new MobEffectInstance(MobEffects.FIRE_RESISTANCE, 160, 0, false, true));
                    }
                    ctx.level().sendParticles(ParticleTypes.CLOUD,
                            ctx.center().x, ctx.center().y + 1.0, ctx.center().z, 24, 1.2, 0.5, 1.2, 0.05);
                })
                .build());

        registerSignatureChord(SignatureChord.builder("arc_tide_rhapsody")
                .displayName("感电谐律 · 雷涌渊潮")
                .color(0xFF55DDFF)
                .priority(20)
                .containsElements(List.of(Elements.ARC, Elements.TIDE))
                .triggers(ChainTriggerTime.CHORD_RELEASE, ChainTriggerTime.FINISHER)
                .handler(ctx -> {
                    AABB box = new AABB(ctx.center(), ctx.center()).inflate(5.5);
                    int arcs = 0;
                    for (LivingEntity enemy : ctx.level().getEntitiesOfClass(LivingEntity.class, box,
                            e -> e.isAlive() && !(e instanceof Player))) {
                        if (arcs++ >= 6) {
                            break;
                        }
                        DamageHelper.hurtAndResetIFrames(enemy,
                                TcdexDamageSources.derivedElement(ctx.triggerPlayer(), Elements.ARC), 4.0f);
                        ElementalEntityAccess.of(enemy).addImbalance(20.0f, Elements.ARC, 60);
                    }
                    for (Player ally : ctx.recipients()) {
                        ally.addEffect(new MobEffectInstance(MobEffects.MOVEMENT_SPEED, 140, 0, false, true));
                    }
                })
                .build());

        registerSignatureChord(SignatureChord.builder("stasis_strand_lattice")
                .displayName("静滞织网 · 冰丝囚笼")
                .color(0xFF44EEAA)
                .priority(20)
                .containsElements(List.of(Elements.STASIS, Elements.STRAND))
                .triggers(ChainTriggerTime.CHORD_RELEASE, ChainTriggerTime.FINISHER)
                .handler(ctx -> {
                    AABB box = new AABB(ctx.center(), ctx.center()).inflate(5.5);
                    for (LivingEntity enemy : ctx.level().getEntitiesOfClass(LivingEntity.class, box,
                            e -> e.isAlive() && !(e instanceof Player))) {
                        enemy.addEffect(new MobEffectInstance(MobEffects.MOVEMENT_SLOWDOWN, 100, 3, false, true));
                        enemy.addEffect(new MobEffectInstance(MobEffects.WEAKNESS, 100, 0, false, true));
                        ElementalEntityAccess.of(enemy).addImbalance(25.0f, Elements.STASIS, 60);
                    }
                })
                .build());

        registerSignatureChord(SignatureChord.builder("void_moon_requiem")
                .displayName("永夜安魂曲 · 虚空月蚀")
                .color(0xFFB366FF)
                .priority(22)
                .containsElements(List.of(Elements.VOID, Elements.MOON))
                .triggers(ChainTriggerTime.CHORD_RELEASE, ChainTriggerTime.FINISHER)
                .handler(ctx -> {
                    AABB box = new AABB(ctx.center(), ctx.center()).inflate(5.5);
                    for (LivingEntity enemy : ctx.level().getEntitiesOfClass(LivingEntity.class, box,
                            e -> e.isAlive() && !(e instanceof Player))) {
                        float bonus = Math.max(4.0f, enemy.getMaxHealth() * 0.06f);
                        DamageHelper.hurtAndResetIFrames(enemy,
                                TcdexDamageSources.derivedElement(ctx.triggerPlayer(), Elements.VOID), bonus);
                    }
                    for (Player ally : ctx.recipients()) {
                        float current = PlayerOvershieldService.getShield(ally);
                        float max = PlayerOvershieldService.getMaxShield(ally);
                        PlayerOvershieldService.setShield(ally, Math.min(max, current + max * 0.25f));
                    }
                })
                .build());

        registerSignatureChord(SignatureChord.builder("sinkstar_solar_meteor")
                .displayName("天穹陨落 · 曜星镇魂")
                .color(0xFFFFAA33)
                .priority(20)
                .containsElements(List.of(Elements.SINKSTAR, Elements.SOLAR))
                .triggers(ChainTriggerTime.CHORD_RELEASE, ChainTriggerTime.FINISHER)
                .handler(ctx -> {
                    AABB box = new AABB(ctx.center(), ctx.center()).inflate(5.0);
                    for (LivingEntity enemy : ctx.level().getEntitiesOfClass(LivingEntity.class, box,
                            e -> e.isAlive() && !(e instanceof Player))) {
                        DamageHelper.hurtAndResetIFrames(enemy,
                                TcdexDamageSources.derivedElement(ctx.triggerPlayer(), Elements.SINKSTAR), 5.5f);
                        ElementalEntityAccess.of(enemy).addImbalance(30.0f, Elements.SINKSTAR, 60);
                    }
                })
                .build());

        registerSignatureChord(SignatureChord.builder("mistflow_tempest_fantasia")
                .displayName("千风狂想曲 · 流雾扩奏")
                .color(0xFF88FFEE)
                .priority(18)
                .minStage(3)
                .containsElements(List.of(Elements.MISTFLOW))
                .triggers(ChainTriggerTime.CHORD_RELEASE, ChainTriggerTime.FINISHER)
                .handler(ctx -> {
                    AABB box = new AABB(ctx.center(), ctx.center()).inflate(7.0);
                    for (LivingEntity enemy : ctx.level().getEntitiesOfClass(LivingEntity.class, box,
                            e -> e.isAlive() && !(e instanceof Player))) {
                        for (Element el : ctx.chord().distinctElements()) {
                            ElementalEntityAccess.of(enemy).addElementState(el, 1.5f, 100);
                        }
                    }
                    for (Player ally : ctx.recipients()) {
                        ally.addEffect(new MobEffectInstance(MobEffects.MOVEMENT_SPEED, 160, 1, false, true));
                    }
                })
                .build());

        registerSignatureChord(SignatureChord.builder("primal_twilight_cadenza")
                .displayName("破晓暮光曲 · 双极共鸣")
                .color(0xFFF6D365)
                .priority(25)
                .minStage(4)
                .archetype(ChordArchetype.TWILIGHT_ECLIPSE)
                .triggers(ChainTriggerTime.CHORD_RELEASE, ChainTriggerTime.FINISHER)
                .handler(ctx -> {
                    for (Player ally : ctx.recipients()) {
                        TranscendenceService.setLightEnergy(ally, TranscendenceService.getLightEnergy(ally) + 12.0f);
                        TranscendenceService.setDarkEnergy(ally, TranscendenceService.getDarkEnergy(ally) + 12.0f);
                    }
                    ctx.level().sendParticles(ParticleTypes.FLASH,
                            ctx.center().x, ctx.center().y + 1.2, ctx.center().z, 1, 0, 0, 0, 0);
                })
                .build());
    }
}
