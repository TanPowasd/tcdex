package org.tp.tcdex.domain.chain;

import net.minecraft.core.BlockPos;
import net.minecraft.network.chat.Component;
import net.minecraft.server.level.ServerLevel;
import net.minecraft.sounds.SoundEvents;
import net.minecraft.sounds.SoundSource;
import net.minecraft.world.entity.LivingEntity;
import net.minecraft.world.entity.player.Player;
import net.minecraft.world.item.ItemStack;
import net.minecraft.world.phys.AABB;
import net.minecraft.world.phys.Vec3;
import org.tp.tcdex.api.chain.ChainNote;
import org.tp.tcdex.api.chain.ChainTriggerTime;
import org.tp.tcdex.api.chain.ChordDescriptor;
import org.tp.tcdex.api.chain.ElementActionType;
import org.tp.tcdex.api.chain.NoteSource;
import org.tp.tcdex.api.chain.SignatureChord;
import org.tp.tcdex.api.element.Element;
import org.tp.tcdex.api.element.Elements;
import org.tp.tcdex.api.spi.ToolBridge;
import org.tp.tcdex.core.config.ConfigSnapshot;
import org.tp.tcdex.domain.damage.DamageHelper;
import org.tp.tcdex.domain.damage.TcdexDamageSources;
import org.tp.tcdex.domain.difficulty.ImbalanceService;
import org.tp.tcdex.domain.progression.ElementMasteryTreeService;
import org.tp.tcdex.domain.progression.PersonalAffinityResonance;
import org.tp.tcdex.network.packet.ChainFeedbackPacket;
import org.tp.tcdex.state.entity.ElementalEntityAccess;
import org.tp.tcdex.state.entity.EntityElementalComponent;
import org.tp.tcdex.state.player.PlayerCombatProfile;
import org.tp.tcdex.state.world.LevelCombatCapability;
import org.tp.tcdex.state.world.LevelCombatWorld;

import javax.annotation.Nullable;
import java.util.List;

/**
 * 单人独奏引擎（Solo Symphony）：
 * 通过起手直铸、协奏槽凝音、3 秒切武变奏冲击、反应逆向吸音、破盾剥离与环境汲取，
 * 让单人玩家无需繁琐切包也能高速编织多元素四槽乐章。
 */
public final class SoloChainEngine {

    private static final long REACTION_NOTE_COOLDOWN_TICKS = 30L;
    private static final long AMBIENT_SIPHON_COOLDOWN_TICKS = 80L;
    private static final float SWAP_SHOCKWAVE_DAMAGE = 3.5f;
    private static final float SWAP_SHOCKWAVE_RADIUS = 3.0f;
    private static final float SWAP_BONUS_IMBALANCE = 25.0f;

    private SoloChainEngine() {
    }

    public static void onElementAction(
            ServerLevel level,
            Player player,
            PlayerCombatProfile profile,
            Element element,
            ElementActionType actionType,
            @Nullable LivingEntity target,
            long now
    ) {
        if (element.isPseudo()) {
            return;
        }
        ConfigSnapshot.ChainSettings cfg = ConfigSnapshot.get().chain();
        profile.markChainAction(now);
        ElementMasteryTreeService.addXp(player, element, 2.0f);

        if (target != null && target != player && target.isAlive() && !(target instanceof Player)) {
            profile.setFocusTarget(target.getId(), target.getUUID());
        }

        String tag = ChainModeResolver.shortTag(player);
        boolean engraved = false;

        if (actionType == ElementActionType.BURST) {
            engraved = profile.tryAppendSoloNote(
                    new ChainNote(element, NoteSource.BURST, now, player.getUUID(), tag),
                    now, cfg.cadenzaWindowTicks());
            profile.setLastWeaponNoteElement(element);
            profile.setSwapWindowUntil(now + cfg.swapWindowTicks());
        } else if (actionType == ElementActionType.ECHO) {
            if (profile.lastAmbientNoteTick() == PlayerCombatProfile.NEVER_TICK
                    || now - profile.lastAmbientNoteTick() >= 40L) {
                engraved = profile.tryAppendSoloNote(
                        new ChainNote(element, NoteSource.ENVIRONMENT, now, player.getUUID(), tag),
                        now, cfg.cadenzaWindowTicks());
                if (engraved) {
                    profile.setLastAmbientNoteTick(now);
                }
            }
        } else if (profile.soloNotes().isEmpty()) {
            // 1. 空谱首击直铸第 I 槽起手音符
            engraved = profile.tryAppendSoloNote(
                    new ChainNote(element, NoteSource.OPENING, now, player.getUUID(), tag),
                    now, cfg.cadenzaWindowTicks());
            profile.setLastWeaponNoteElement(element);
            profile.setSwapWindowUntil(now + cfg.swapWindowTicks());
            profile.setSoloConcerto(25.0f);
        } else if (profile.lastWeaponNoteElement() != null && !element.equals(profile.lastWeaponNoteElement())) {
            // 2. 切换异色主副手/武器：变奏窗内触发高亮切武变奏冲击，窗外亦直铸普通音符
            boolean inSwapWindow = profile.isSwapWindowActive(now);
            NoteSource noteSource = inSwapWindow ? NoteSource.SWAP : NoteSource.WEAPON;
            engraved = profile.tryAppendSoloNote(
                    new ChainNote(element, noteSource, now, player.getUUID(), tag),
                    now, cfg.cadenzaWindowTicks());
            profile.setLastWeaponNoteElement(element);
            profile.setSwapWindowUntil(now + cfg.swapWindowTicks());
            if (engraved && inSwapWindow) {
                triggerSwapVariationShockwave(level, player, element, target);
            }
        } else {
            // 3. 同武器持续连击推进协奏值，满 100 凝聚一枚新音符
            float baseGain = actionType == ElementActionType.SKILL
                    ? cfg.soloConcertoPerHit() * 1.3f
                    : cfg.soloConcertoPerHit();
            float gain = computeConcertoGain(player, element, baseGain);
            if (profile.soloNotes().size() < PlayerCombatProfile.MAX_SOLO_NOTES) {
                float total = profile.soloConcerto() + gain;
                if (total >= PlayerCombatProfile.MAX_CONCERTO) {
                    profile.setSoloConcerto(total - PlayerCombatProfile.MAX_CONCERTO);
                    NoteSource src = actionType == ElementActionType.SKILL ? NoteSource.SKILL : NoteSource.WEAPON;
                    engraved = profile.tryAppendSoloNote(
                            new ChainNote(element, src, now, player.getUUID(), tag),
                            now, cfg.cadenzaWindowTicks());
                    profile.setLastWeaponNoteElement(element);
                    profile.setSwapWindowUntil(now + cfg.swapWindowTicks());
                } else {
                    profile.setSoloConcerto(total);
                }
            }
            // 4. 单人环境共鸣汲取（雨水/潮湿/残响/元素痕迹自动补入异色音符）
            if (trySiphonEnvironmentNote(level, player, profile, element, target, now, cfg)) {
                engraved = true;
            }
        }

        if (engraved) {
            onSoloNoteEngraved(level, player, profile, target, now);
        }
        ChainService.syncPlayerChainState(player, profile, now);
    }

    public static void onReactionCompleted(
            ServerLevel level,
            Player player,
            PlayerCombatProfile profile,
            LivingEntity target,
            Element auraElement,
            Element triggerElement,
            long now
    ) {
        if (profile.lastReactionNoteTick() != PlayerCombatProfile.NEVER_TICK
                && now - profile.lastReactionNoteTick() < REACTION_NOTE_COOLDOWN_TICKS) {
            return;
        }
        Element candidate = pickDistinctReactionElement(profile, auraElement, triggerElement);
        if (candidate == null || candidate.isPseudo()) {
            return;
        }
        ConfigSnapshot.ChainSettings cfg = ConfigSnapshot.get().chain();
        boolean engraved = profile.tryAppendSoloNote(
                new ChainNote(candidate, NoteSource.REACTION, now, player.getUUID(), ChainModeResolver.shortTag(player)),
                now, cfg.cadenzaWindowTicks());
        if (engraved) {
            profile.setLastReactionNoteTick(now);
            if (target != player && !(target instanceof Player) && target.isAlive()) {
                ElementalEntityAccess.of(target).addImbalance(12.0f, candidate, ImbalanceService.BREAK_DURATION_TICKS);
            }
            onSoloNoteEngraved(level, player, profile, target, now);
            ChainService.syncPlayerChainState(player, profile, now);
        }
    }

    public static void onMonsterShieldBroken(
            ServerLevel level,
            Player player,
            PlayerCombatProfile profile,
            LivingEntity target,
            Element shieldElement,
            @Nullable Element attackElement,
            long now
    ) {
        Element stripped = (shieldElement != null && !shieldElement.isPseudo()) ? shieldElement : attackElement;
        if (stripped == null || stripped.isPseudo()) {
            return;
        }
        ConfigSnapshot.ChainSettings cfg = ConfigSnapshot.get().chain();
        boolean engraved = profile.tryAppendSoloNote(
                new ChainNote(stripped, NoteSource.SHIELD_BREAK, now, player.getUUID(), ChainModeResolver.shortTag(player)),
                now, cfg.cadenzaWindowTicks());
        if (engraved) {
            onSoloNoteEngraved(level, player, profile, target, now);
            ChainService.syncPlayerChainState(player, profile, now);
        }
    }

    public static boolean handleSmartAction(
            ServerLevel level,
            Player player,
            PlayerCombatProfile profile,
            int aimedEntityId,
            long now
    ) {
        if (profile.chainCooldown() > 0) {
            return false;
        }
        ConfigSnapshot.ChainSettings cfg = ConfigSnapshot.get().chain();

        // 优先级 1：破绽目标命定终结（单人仅需 >=1 音符即可处决，且返还半数冷却 + 50 协奏值 + 1 枚破绽回响音符！）
        LivingEntity brokenTarget = ChainService.resolveBrokenTarget(level, player, profile, aimedEntityId);
        if (brokenTarget != null && !profile.soloNotes().isEmpty()) {
            ChordDescriptor chord = ChordAnalyzer.analyze(profile.soloNotes(), profile.isSoloCadenzaActive(now));
            if (chord == null) {
                return false;
            }
            EntityElementalComponent brokenComp = ElementalEntityAccess.of(brokenTarget);
            Element breakSource = brokenComp.breakSource();

            ChordSkillExecutor.executeChord(level, brokenTarget.position(), player, List.of(player), chord, brokenTarget, true);
            BreakFinisherRegistry.execute(level, player, brokenTarget, chord.distinctElements(), breakSource);
            SignatureChordRegistry.triggerMatching(
                    level, brokenTarget.position(), player, List.of(player), chord, ChainTriggerTime.FINISHER, brokenTarget);
            ChainService.dispatchToolFinisher(player, brokenTarget, chord);
            brokenComp.resetImbalance();

            String finisherTitle = BreakFinisherRegistry.finisherName(breakSource, chord.distinctElements());
            int titleColor = breakSource != null ? breakSource.color() : chord.leadElement().color();
            ChainService.sendFeedback(player, Component.literal(finisherTitle), titleColor, ChainFeedbackPacket.KIND_FINISHER);

            int buffDuration = ChainService.foldFinaleDuration(player, cfg.soloFinaleDurationTicks());
            int baseCooldown = ChainService.foldCooldown(player, cfg.baseCooldownTicks());
            profile.applyFinaleBuff(chord.archetype(), chord.leadElement(), chord.codaElement(), chord.stage(), buffDuration);

            // 单人处决回流：半冷却 + 50 协奏 + 1 枚破绽回响起手音符
            profile.clearSoloScore();
            profile.clearFocusTarget();
            profile.setChainCooldown(Math.max(10, baseCooldown / 2));
            profile.setSoloConcerto(50.0f);
            Element echoElement = (breakSource != null && !breakSource.isPseudo()) ? breakSource : chord.codaElement();
            profile.tryAppendSoloNote(
                    new ChainNote(echoElement, NoteSource.FINISHER_ECHO, now, player.getUUID(), ChainModeResolver.shortTag(player)),
                    now, cfg.cadenzaWindowTicks());
            profile.setLastWeaponNoteElement(echoElement);
            profile.setSwapWindowUntil(now + cfg.swapWindowTicks());

            ChainService.syncPlayerChainState(player, profile, now);
            return true;
        }

        // 优先级 2：>=2 枚音符随时自由奏响单人和弦主动技
        if (profile.soloNotes().size() < 2) {
            return false;
        }
        ChordDescriptor chord = ChordAnalyzer.analyze(profile.soloNotes(), profile.isSoloCadenzaActive(now));
        if (chord == null) {
            return false;
        }

        LivingEntity focusEntity = ChainService.resolveTargetEntity(level, player, profile, aimedEntityId, 10.0);
        Vec3 center = focusEntity != null ? focusEntity.position() : player.position();

        ChordSkillExecutor.executeChord(level, center, player, List.of(player), chord, focusEntity, false);
        SignatureChord featured = SignatureChordRegistry.triggerMatching(
                level, center, player, List.of(player), chord, ChainTriggerTime.CHORD_RELEASE, focusEntity);
        ChainService.dispatchToolChordRelease(player, chord, focusEntity);

        if (featured != null) {
            ChainService.sendFeedback(player, Component.literal(featured.displayName()),
                    featured.color(), ChainFeedbackPacket.KIND_SIGNATURE);
        } else {
            Component title = Component.translatable(chord.archetype().translationKey());
            if (chord.cadenzaActive()) {
                title = title.copy().append(" ✦华彩✦");
            }
            ChainService.sendFeedback(player, title, chord.archetype().accentColor(), ChainFeedbackPacket.KIND_CHORD);
        }

        int buffDuration = ChainService.foldFinaleDuration(player, cfg.soloFinaleDurationTicks());
        int cooldown = ChainService.foldCooldown(player, cfg.baseCooldownTicks());
        profile.clearSoloScore();
        profile.applyFinaleBuff(chord.archetype(), chord.leadElement(), chord.codaElement(), chord.stage(), buffDuration);
        profile.setChainCooldown(cooldown);

        ChainService.syncPlayerChainState(player, profile, now);
        return true;
    }

    private static void triggerSwapVariationShockwave(
            ServerLevel level, Player player, Element element, @Nullable LivingEntity target
    ) {
        Vec3 center = (target != null && !(target instanceof Player)) ? target.position() : player.position();
        AABB box = new AABB(center, center).inflate(SWAP_SHOCKWAVE_RADIUS);
        for (LivingEntity enemy : level.getEntitiesOfClass(LivingEntity.class, box,
                e -> e.isAlive() && !(e instanceof Player))) {
            DamageHelper.hurtAndResetIFrames(enemy,
                    TcdexDamageSources.derivedElement(player, element), SWAP_SHOCKWAVE_DAMAGE);
            EntityElementalComponent comp = ElementalEntityAccess.of(enemy);
            comp.addElementState(element, 1.5f, 90);
            comp.addImbalance(SWAP_BONUS_IMBALANCE, element, ImbalanceService.BREAK_DURATION_TICKS);
        }
        level.playSound(null, center.x, center.y, center.z,
                SoundEvents.AMETHYST_BLOCK_RESONATE, SoundSource.PLAYERS, 0.9F, 1.45F);
        level.sendParticles(element.particle(), center.x, center.y + 0.9, center.z, 18, 0.7, 0.3, 0.7, 0.06);
        ChainService.sendFeedback(player, Component.translatable("hud.tcdex.chain.swap_variation"),
                element.color(), ChainFeedbackPacket.KIND_VARIATION);
    }

    private static boolean trySiphonEnvironmentNote(
            ServerLevel level,
            Player player,
            PlayerCombatProfile profile,
            Element weaponElement,
            @Nullable LivingEntity target,
            long now,
            ConfigSnapshot.ChainSettings cfg
    ) {
        if (profile.soloNotes().size() >= PlayerCombatProfile.MAX_SOLO_NOTES) {
            return false;
        }
        if (profile.lastAmbientNoteTick() != PlayerCombatProfile.NEVER_TICK
                && now - profile.lastAmbientNoteTick() < AMBIENT_SIPHON_COOLDOWN_TICKS) {
            return false;
        }
        BlockPos refPos = target != null ? target.blockPosition() : player.blockPosition();
        Element ambient = detectAmbientElement(level, player, target, refPos);
        if (ambient == null || ambient.isPseudo() || ambient.equals(weaponElement)) {
            return false;
        }
        boolean engraved = profile.tryAppendSoloNote(
                new ChainNote(ambient, NoteSource.ENVIRONMENT, now, player.getUUID(), ChainModeResolver.shortTag(player)),
                now, cfg.cadenzaWindowTicks());
        if (engraved) {
            profile.setLastAmbientNoteTick(now);
            level.sendParticles(ambient.particle(),
                    player.getX(), player.getY() + 1.1, player.getZ(), 10, 0.35, 0.35, 0.35, 0.03);
        }
        return engraved;
    }

    @Nullable
    private static Element detectAmbientElement(
            ServerLevel level, Player player, @Nullable LivingEntity target, BlockPos refPos
    ) {
        Element echoEl = ElementalEchoService.peekNearestElement(level, refPos, 5.0);
        if (echoEl != null) {
            return echoEl;
        }
        LevelCombatWorld world = LevelCombatCapability.get(level).orElse(null);
        if (world != null) {
            for (LevelCombatWorld.ActiveTrace trace : world.mutableTraces()) {
                if (trace.pos().distSqr(refPos) <= 16.0) {
                    return trace.element();
                }
            }
        }
        if (player.isInWaterOrRain() || (target != null && target.isInWaterOrRain())) {
            return Elements.TIDE;
        }
        if (target != null && target.isOnFire()) {
            return Elements.SOLAR;
        }
        return null;
    }

    @Nullable
    private static Element pickDistinctReactionElement(
            PlayerCombatProfile profile, @Nullable Element aura, @Nullable Element trigger
    ) {
        List<ChainNote> existing = profile.soloNotes();
        if (aura != null && !aura.isPseudo() && existing.stream().noneMatch(n -> aura.equals(n.element()))) {
            return aura;
        }
        if (trigger != null && !trigger.isPseudo() && existing.stream().noneMatch(n -> trigger.equals(n.element()))) {
            return trigger;
        }
        return (aura != null && !aura.isPseudo()) ? aura : trigger;
    }

    private static float computeConcertoGain(Player player, Element element, float baseGain) {
        float gain = baseGain;
        if (ToolBridge.isActive()) {
            ToolBridge bridge = ToolBridge.get();
            for (ItemStack tool : bridge.heldUsableTools(player)) {
                gain = bridge.modifyConcertoGain(tool, element, ElementActionType.MELEE, gain);
            }
        }
        gain *= PersonalAffinityResonance.getChainContributionMultiplier(player);
        gain *= ElementMasteryTreeService.getChainContributionMultiplier(player, element);
        return Math.max(0.0f, gain);
    }

    private static void onSoloNoteEngraved(
            ServerLevel level, Player player, PlayerCombatProfile profile, @Nullable LivingEntity target, long now
    ) {
        int count = profile.soloNotes().size();
        float pitch = 1.0f + count * 0.16f;
        level.playSound(null, player.getX(), player.getY(), player.getZ(),
                SoundEvents.NOTE_BLOCK_CHIME.value(), SoundSource.PLAYERS, 0.65F, pitch);
        if (count >= PlayerCombatProfile.MAX_SOLO_NOTES) {
            level.playSound(null, player.getX(), player.getY(), player.getZ(),
                    SoundEvents.AMETHYST_BLOCK_CHIME, SoundSource.PLAYERS, 1.0F, 1.55F);
        }
        ChordDescriptor current = ChordAnalyzer.analyze(profile.soloNotes(), profile.isSoloCadenzaActive(now));
        if (current != null) {
            Vec3 center = target != null ? target.position() : player.position();
            SignatureChordRegistry.triggerMatching(
                    level, center, player, List.of(player), current, ChainTriggerTime.NOTE_ENGRAVED, target);
        }
    }
}
