package org.tp.tcdex.domain.chain;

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
import org.tp.tcdex.domain.element.WeaponElementResolver;
import org.tp.tcdex.domain.progression.ElementEnergyService;
import org.tp.tcdex.domain.progression.ElementMasteryTreeService;
import org.tp.tcdex.domain.progression.TranscendenceService;
import org.tp.tcdex.domain.reaction.ReactionEngine;
import org.tp.tcdex.domain.shield.PlayerOvershieldService;
import org.tp.tcdex.network.packet.ChainFeedbackPacket;
import org.tp.tcdex.state.entity.ElementalEntityAccess;
import org.tp.tcdex.state.entity.EntityElementalComponent;
import org.tp.tcdex.state.player.PlayerCombatCapability;
import org.tp.tcdex.state.player.PlayerCombatProfile;
import org.tp.tcdex.state.world.CoopEnsembleSession;
import org.tp.tcdex.state.world.LevelCombatCapability;
import org.tp.tcdex.state.world.LevelCombatWorld;

import javax.annotation.Nullable;
import java.util.ArrayList;
import java.util.Iterator;
import java.util.List;
import java.util.UUID;

/**
 * 多人战团合奏引擎（Co-op Ensemble）：
 * 聚焦队友间的交错接力（Relay Burst）、远程按 {@code C} 协奏支援（Support Strike）、
 * 未满 4 槽防误触抢引爆保护，以及全员共享终章余韵、护盾与精通经验回报。
 */
public final class CoopChainEngine {

    private static final float RELAY_BURST_DAMAGE = 4.5f;
    private static final float RELAY_BURST_RADIUS = 4.0f;
    private static final float RELAY_IMBALANCE = 35.0f;
    private static final float SAME_PLAYER_CONCERTO_GAIN = 25.0f;

    private CoopChainEngine() {
    }

    public static void onElementAction(
            ServerLevel level,
            CoopEnsembleSession session,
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
        // 多人模式下屏蔽残响碎音干扰，让每位队友专注自身主武器与支援分工
        if (actionType == ElementActionType.ECHO) {
            return;
        }

        ConfigSnapshot.ChainSettings cfg = ConfigSnapshot.get().chain();
        profile.markChainAction(now);
        session.addParticipant(player);
        session.touch(now);
        ElementMasteryTreeService.addXp(player, element, 2.5f);

        if (target != null && target != player && target.isAlive() && !(target instanceof Player)) {
            profile.setFocusTarget(target.getId(), target.getUUID());
            session.setFocusTargetEntityId(target.getId());
            session.setAnchorPos(target.position());
        }

        if (session.isFull()) {
            broadcastSessionSync(level, session, now);
            return;
        }

        String tag = ChainModeResolver.shortTag(player);
        boolean engraved = false;

        if (session.notes().isEmpty()) {
            // 第 I 槽起手立调：打开队友接力窗口
            engraved = session.appendNote(new ChainNote(element, NoteSource.OPENING, now, player.getUUID(), tag));
            session.openRelayWindow(player.getUUID(), now + cfg.relayWindowTicks());
            session.setTeamConcerto(20.0f);
        } else if (!session.isLastContributor(player.getUUID())) {
            // 异名队友交错攻击：直接触发协奏接力冲击并填入高亮音符！
            Element prevElement = session.notes().get(session.notes().size() - 1).element();
            engraved = session.appendNote(new ChainNote(element, NoteSource.COOP_RELAY, now, player.getUUID(), tag));
            session.openRelayWindow(player.getUUID(), now + cfg.relayWindowTicks());
            session.setTeamConcerto(0.0f);
            if (engraved) {
                triggerRelayBurst(level, session.anchorPos(), player, prevElement, element, false);
            }
        } else if (actionType == ElementActionType.BURST) {
            engraved = session.appendNote(new ChainNote(element, NoteSource.BURST, now, player.getUUID(), tag));
            session.openRelayWindow(player.getUUID(), now + cfg.relayWindowTicks());
        } else {
            // 同一玩家连续攻击仅推进合奏协奏值（满 100 兜底补音，鼓励换手接力同时避免卡死）
            float gain = SAME_PLAYER_CONCERTO_GAIN;
            if (ToolBridge.isActive()) {
                ToolBridge bridge = ToolBridge.get();
                for (ItemStack tool : bridge.heldUsableTools(player)) {
                    gain = bridge.modifyConcertoGain(tool, element, actionType, gain);
                }
            }
            float total = session.addTeamConcerto(gain);
            if (total >= 100.0f) {
                session.setTeamConcerto(0.0f);
                engraved = session.appendNote(new ChainNote(element, NoteSource.WEAPON, now, player.getUUID(), tag));
                session.openRelayWindow(player.getUUID(), now + cfg.relayWindowTicks());
            }
        }

        if (engraved) {
            if (session.isFull()) {
                session.openCadenza(now + cfg.cadenzaWindowTicks());
                level.playSound(null, session.anchorPos().x, session.anchorPos().y, session.anchorPos().z,
                        SoundEvents.BEACON_POWER_SELECT, SoundSource.PLAYERS, 1.0F, 1.45F);
            } else {
                float pitch = 1.0f + session.notes().size() * 0.16f;
                level.playSound(null, session.anchorPos().x, session.anchorPos().y, session.anchorPos().z,
                        SoundEvents.NOTE_BLOCK_BELL.value(), SoundSource.PLAYERS, 0.85F, pitch);
            }

            List<Player> members = resolveSessionPlayers(level, session, player);
            ChordDescriptor current = ChordAnalyzer.analyze(session.notes(), session.isCadenzaActive(now));
            if (current != null) {
                SignatureChordRegistry.triggerMatching(
                        level, session.anchorPos(), player, members, current, ChainTriggerTime.NOTE_ENGRAVED, target);
            }
        }

        broadcastSessionSync(level, session, now);
    }

    public static boolean handleSmartAction(
            ServerLevel level,
            CoopEnsembleSession session,
            Player player,
            PlayerCombatProfile profile,
            int aimedEntityId,
            long now
    ) {
        ConfigSnapshot.ChainSettings cfg = ConfigSnapshot.get().chain();
        List<Player> members = resolveSessionPlayers(level, session, player);

        // 优先级 1：战场存在破绽怪物 -> 合奏命定终结（任意参战队友均可处决，全队共享收益！）
        LivingEntity brokenTarget = resolveSessionBrokenTarget(level, session, player, profile, aimedEntityId);
        if (brokenTarget != null && !session.notes().isEmpty() && profile.chainCooldown() <= 0) {
            ChordDescriptor chord = ChordAnalyzer.analyze(session.notes(), session.isCadenzaActive(now));
            if (chord == null) {
                return false;
            }
            EntityElementalComponent brokenComp = ElementalEntityAccess.of(brokenTarget);
            Element breakSource = brokenComp.breakSource();

            ChordSkillExecutor.executeChord(level, brokenTarget.position(), player, members, chord, brokenTarget, true);
            BreakFinisherRegistry.execute(level, player, brokenTarget, chord.distinctElements(), breakSource);
            SignatureChordRegistry.triggerMatching(
                    level, brokenTarget.position(), player, members, chord, ChainTriggerTime.FINISHER, brokenTarget);
            ChainService.dispatchToolFinisher(player, brokenTarget, chord);
            brokenComp.resetImbalance();

            String finisherTitle = BreakFinisherRegistry.finisherName(breakSource, chord.distinctElements()) + " · 合奏";
            int color = breakSource != null ? breakSource.color() : chord.leadElement().color();
            distributeEnsembleRewards(members, chord, cfg.coopFinaleDurationTicks(),
                    Component.literal(finisherTitle), color, ChainFeedbackPacket.KIND_FINISHER);

            int cooldown = ChainService.foldCooldown(player, cfg.baseCooldownTicks());
            profile.setChainCooldown(Math.max(15, cooldown / 2));
            concludeSession(level, session, members, now);
            return true;
        }

        // 优先级 2：4/4 满谱 -> 战团终章合奏爆发
        if (session.isFull()) {
            if (profile.chainCooldown() > 0) {
                return false;
            }
            ChordDescriptor chord = ChordAnalyzer.analyze(session.notes(), session.isCadenzaActive(now));
            if (chord == null) {
                return false;
            }
            LivingEntity focusEntity = resolveSessionTargetEntity(level, session, player, profile, aimedEntityId);
            Vec3 center = focusEntity != null ? focusEntity.position() : session.anchorPos();

            ChordSkillExecutor.executeChord(level, center, player, members, chord, focusEntity, false);
            SignatureChord featured = SignatureChordRegistry.triggerMatching(
                    level, center, player, members, chord, ChainTriggerTime.CHORD_RELEASE, focusEntity);
            ChainService.dispatchToolChordRelease(player, chord, focusEntity);

            Component popupTitle;
            int popupColor;
            int popupKind;
            if (featured != null) {
                popupTitle = Component.literal(featured.displayName() + " · 合奏");
                popupColor = featured.color();
                popupKind = ChainFeedbackPacket.KIND_SIGNATURE;
            } else {
                popupTitle = Component.translatable(chord.archetype().translationKey()).append(" · 合奏");
                if (chord.cadenzaActive()) {
                    popupTitle = Component.empty().append(popupTitle).append(" ✦华彩✦");
                }
                popupColor = chord.archetype().accentColor();
                popupKind = ChainFeedbackPacket.KIND_CHORD;
            }

            distributeEnsembleRewards(members, chord, cfg.coopFinaleDurationTicks(), popupTitle, popupColor, popupKind);
            profile.setChainCooldown(ChainService.foldCooldown(player, cfg.baseCooldownTicks()));
            concludeSession(level, session, members, now);
            return true;
        }

        // 优先级 3：未满 4 槽时绝不提前泄放浪费，而是让异名队友触发「远程协奏支援射线 (COOP_SUPPORT)」！
        if (!session.notes().isEmpty()
                && !session.isLastContributor(player.getUUID())
                && canUseRelaySupport(profile, now, cfg.relaySupportCooldownTicks())) {
            Element supportElement = resolveSupportElement(player, profile);
            Element prevElement = session.notes().get(session.notes().size() - 1).element();
            String tag = ChainModeResolver.shortTag(player);

            if (session.appendNote(new ChainNote(supportElement, NoteSource.COOP_SUPPORT, now, player.getUUID(), tag))) {
                profile.setLastRelaySupportTick(now);
                profile.markChainAction(now);
                session.addParticipant(player);
                session.openRelayWindow(player.getUUID(), now + cfg.relayWindowTicks());
                session.setTeamConcerto(0.0f);
                session.touch(now);

                if (aimedEntityId >= 0 && level.getEntity(aimedEntityId) instanceof LivingEntity aimed
                        && aimed.isAlive() && !(aimed instanceof Player)) {
                    session.setFocusTargetEntityId(aimed.getId());
                    session.setAnchorPos(aimed.position());
                }

                spawnSupportBeam(level, player.getEyePosition(), session.anchorPos().add(0.0, 0.8, 0.0), supportElement);
                triggerRelayBurst(level, session.anchorPos(), player, prevElement, supportElement, true);

                if (session.isFull()) {
                    session.openCadenza(now + cfg.cadenzaWindowTicks());
                    level.playSound(null, session.anchorPos().x, session.anchorPos().y, session.anchorPos().z,
                            SoundEvents.BEACON_POWER_SELECT, SoundSource.PLAYERS, 1.0F, 1.5F);
                }

                ElementMasteryTreeService.addXp(player, supportElement, 3.0f);
                ChainService.sendFeedback(player, Component.translatable("hud.tcdex.chain.coop_relay"),
                        supportElement.color(), ChainFeedbackPacket.KIND_VARIATION);
                broadcastSessionSync(level, session, now);
                return true;
            }
        }
        return false;
    }

    public static boolean canUseRelaySupport(PlayerCombatProfile profile, long now, int relayCooldownTicks) {
        return profile.lastRelaySupportTick() == PlayerCombatProfile.NEVER_TICK
                || now - profile.lastRelaySupportTick() >= relayCooldownTicks;
    }

    public static void tickSessions(ServerLevel level, LevelCombatWorld world) {
        List<CoopEnsembleSession> sessions = world.mutableCoopSessions();
        if (sessions.isEmpty()) {
            return;
        }
        long now = level.getGameTime();
        int lifetime = ConfigSnapshot.get().chain().noteLifetimeTicks();
        Iterator<CoopEnsembleSession> it = sessions.iterator();
        while (it.hasNext()) {
            CoopEnsembleSession session = it.next();
            if (session.isExpired(now, lifetime)) {
                it.remove();
                for (UUID memberId : session.participants()) {
                    Player p = ChainModeResolver.findPlayer(level, memberId);
                    if (p != null) {
                        PlayerCombatProfile prof = PlayerCombatCapability.getOrNull(p);
                        if (prof != null && session.sessionId().equals(prof.activeCoopSessionId())) {
                            prof.setActiveCoopSessionId(null);
                            ChainService.syncPlayerChainState(p, prof, now);
                        }
                    }
                }
                continue;
            }
            if (now % 5 == 0) {
                broadcastSessionSync(level, session, now);
            }
        }
    }

    private static void triggerRelayBurst(
            ServerLevel level, Vec3 center, Player player,
            Element previousElement, Element relayElement, boolean rangedSupport
    ) {
        float dmg = rangedSupport ? RELAY_BURST_DAMAGE + 1.0f : RELAY_BURST_DAMAGE;
        AABB box = new AABB(center, center).inflate(RELAY_BURST_RADIUS);
        for (LivingEntity enemy : level.getEntitiesOfClass(LivingEntity.class, box,
                e -> e.isAlive() && !(e instanceof Player))) {
            DamageHelper.hurtAndResetIFrames(enemy,
                    TcdexDamageSources.derivedElement(player, relayElement), dmg);
            EntityElementalComponent comp = ElementalEntityAccess.of(enemy);
            comp.addElementState(relayElement, 1.5f, 100);
            ReactionEngine.tryTriggerReaction(enemy, relayElement, player);
            comp.addImbalance(RELAY_IMBALANCE, relayElement, ImbalanceService.BREAK_DURATION_TICKS);
        }
        level.playSound(null, center.x, center.y, center.z,
                SoundEvents.AMETHYST_BLOCK_CHIME, SoundSource.PLAYERS, 1.0F, 1.35F);
        level.sendParticles(previousElement.particle(), center.x, center.y + 0.9, center.z, 12, 0.6, 0.35, 0.6, 0.04);
        level.sendParticles(relayElement.particle(), center.x, center.y + 0.9, center.z, 16, 0.6, 0.35, 0.6, 0.05);
    }

    private static void spawnSupportBeam(ServerLevel level, Vec3 from, Vec3 to, Element element) {
        Vec3 delta = to.subtract(from);
        double dist = delta.length();
        int steps = Math.min(24, Math.max(4, (int) (dist * 2.5)));
        for (int i = 0; i <= steps; i++) {
            double t = (double) i / steps;
            Vec3 p = from.add(delta.scale(t));
            level.sendParticles(element.particle(), p.x, p.y, p.z, 2, 0.04, 0.04, 0.04, 0.01);
        }
    }

    private static Element resolveSupportElement(Player player, PlayerCombatProfile profile) {
        Element held = WeaponElementResolver.peekHeldElement(player, profile.lastElementId());
        if (held != null && !held.isPseudo()) {
            return held;
        }
        if (profile.primaryAffinity() != null && !profile.primaryAffinity().isPseudo()) {
            return profile.primaryAffinity();
        }
        Element current = ElementEnergyService.getCurrentElement(player);
        if (current != null && !current.isPseudo()) {
            return current;
        }
        return Elements.SOLAR;
    }

    private static void distributeEnsembleRewards(
            List<Player> members,
            ChordDescriptor chord,
            int baseBuffDuration,
            Component popupTitle,
            int popupColor,
            int popupKind
    ) {
        for (Player member : members) {
            PlayerCombatProfile mProf = PlayerCombatCapability.getOrNull(member);
            if (mProf != null) {
                int duration = ChainService.foldFinaleDuration(member, baseBuffDuration);
                mProf.applyFinaleBuff(chord.archetype(), chord.leadElement(), chord.codaElement(), chord.stage(), duration);
            }
            float maxShield = PlayerOvershieldService.getMaxShield(member);
            if (maxShield > 0.0f) {
                float cur = PlayerOvershieldService.getShield(member);
                PlayerOvershieldService.setShield(member, Math.min(maxShield, cur + maxShield * 0.25f));
            }
            ElementEnergyService.addEnergy(member, 10.0f);
            TranscendenceService.gainEnergy(member, chord.leadElement(), 5.0f, 5.0f, 2.5f);
            for (Element el : chord.distinctElements()) {
                ElementMasteryTreeService.addXp(member, el, 5.0f);
            }
            ChainService.sendFeedback(member, popupTitle, popupColor, popupKind);
        }
    }

    private static void concludeSession(ServerLevel level, CoopEnsembleSession session, List<Player> members, long now) {
        LevelCombatCapability.get(level).ifPresent(world -> world.removeCoopSession(session.sessionId()));
        for (Player member : members) {
            PlayerCombatProfile mProf = PlayerCombatCapability.getOrNull(member);
            if (mProf != null) {
                mProf.setActiveCoopSessionId(null);
                ChainService.syncPlayerChainState(member, mProf, now);
            }
        }
    }

    public static List<Player> resolveSessionPlayers(ServerLevel level, CoopEnsembleSession session, Player fallback) {
        List<Player> players = new ArrayList<>(session.participants().size() + 1);
        for (UUID id : session.participants()) {
            Player p = ChainModeResolver.findPlayer(level, id);
            if (p == null) {
                p = session.resolveCachedPlayer(id);
            }
            if (p != null && p.isAlive()) {
                players.add(p);
            }
        }
        if (!players.contains(fallback) && fallback.isAlive()) {
            players.add(fallback);
        }
        return players;
    }

    @Nullable
    private static LivingEntity resolveSessionBrokenTarget(
            ServerLevel level, CoopEnsembleSession session, Player player, PlayerCombatProfile profile, int aimedEntityId
    ) {
        LivingEntity personal = ChainService.resolveBrokenTarget(level, player, profile, aimedEntityId);
        if (personal != null) {
            return personal;
        }
        if (session.focusTargetEntityId() >= 0
                && level.getEntity(session.focusTargetEntityId()) instanceof LivingEntity focused
                && focused.isAlive() && !(focused instanceof Player)
                && ElementalEntityAccess.of(focused).isBroken()
                && focused.distanceToSqr(session.anchorPos()) <= 16.0 * 16.0) {
            return focused;
        }
        AABB box = new AABB(session.anchorPos(), session.anchorPos()).inflate(8.0);
        for (LivingEntity nearby : level.getEntitiesOfClass(LivingEntity.class, box,
                e -> e.isAlive() && !(e instanceof Player))) {
            if (ElementalEntityAccess.of(nearby).isBroken()) {
                return nearby;
            }
        }
        return null;
    }

    @Nullable
    private static LivingEntity resolveSessionTargetEntity(
            ServerLevel level, CoopEnsembleSession session, Player player, PlayerCombatProfile profile, int aimedEntityId
    ) {
        LivingEntity personal = ChainService.resolveTargetEntity(level, player, profile, aimedEntityId, 12.0);
        if (personal != null) {
            return personal;
        }
        if (session.focusTargetEntityId() >= 0
                && level.getEntity(session.focusTargetEntityId()) instanceof LivingEntity focused
                && focused.isAlive() && !(focused instanceof Player)) {
            return focused;
        }
        return null;
    }

    public static void broadcastSessionSync(ServerLevel level, CoopEnsembleSession session, long now) {
        for (UUID memberId : session.participants()) {
            Player member = ChainModeResolver.findPlayer(level, memberId);
            if (member != null) {
                PlayerCombatProfile prof = PlayerCombatCapability.getOrNull(member);
                if (prof != null) {
                    ChainService.syncPlayerChainState(member, prof, now);
                }
            }
        }
    }
}
