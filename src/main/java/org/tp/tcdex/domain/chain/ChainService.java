package org.tp.tcdex.domain.chain;

import net.minecraft.network.chat.Component;
import net.minecraft.server.level.ServerLevel;
import net.minecraft.server.level.ServerPlayer;
import net.minecraft.world.entity.LivingEntity;
import net.minecraft.world.entity.player.Player;
import net.minecraft.world.item.ItemStack;
import net.minecraft.world.phys.AABB;
import org.tp.tcdex.api.chain.ChainModePreference;
import org.tp.tcdex.api.chain.ChainNote;
import org.tp.tcdex.api.chain.ChordDescriptor;
import org.tp.tcdex.api.chain.ElementActionType;
import org.tp.tcdex.api.chain.NoteSource;
import org.tp.tcdex.api.element.Element;
import org.tp.tcdex.api.spi.ToolBridge;
import org.tp.tcdex.core.config.ConfigSnapshot;
import org.tp.tcdex.network.TcdexNetwork;
import org.tp.tcdex.network.packet.ChainFeedbackPacket;
import org.tp.tcdex.network.packet.ChainStateSyncPacket;
import org.tp.tcdex.state.entity.ElementalEntityAccess;
import org.tp.tcdex.state.player.PlayerCombatCapability;
import org.tp.tcdex.state.player.PlayerCombatProfile;
import org.tp.tcdex.state.world.CoopEnsembleSession;

import javax.annotation.Nullable;
import java.util.List;
import java.util.UUID;

/**
 * 原命连携 v3 统一门面服务：
 * 负责将玩家战斗事件与智能单键 {@code C} 路由至单人独奏引擎 {@link SoloChainEngine}
 * 或多人战团合奏引擎 {@link CoopChainEngine}，并维护即时网络同步。
 */
public final class ChainService {

    private static final float FINISHER_MAX_REACH_SQR = 16.0f * 16.0f;
    private static final int ACTION_REQUEST_MIN_INTERVAL = 2;

    private ChainService() {
    }

    public static void report(
            @Nullable Player player,
            @Nullable Element element,
            @Nullable ElementActionType actionType,
            @Nullable LivingEntity target
    ) {
        onElementAction(player, element, actionType, target);
    }

    public static void onElementAction(
            @Nullable Player player,
            @Nullable Element element,
            @Nullable ElementActionType actionType,
            @Nullable LivingEntity target
    ) {
        if (player == null || element == null || actionType == null
                || player.level().isClientSide || !(player.level() instanceof ServerLevel serverLevel)) {
            return;
        }
        PlayerCombatProfile profile = PlayerCombatCapability.getOrNull(player);
        if (profile == null) {
            return;
        }
        long now = serverLevel.getGameTime();

        CoopEnsembleSession coop = ChainModeResolver.resolveSessionForAction(serverLevel, player, profile, target, now);
        if (coop != null) {
            CoopChainEngine.onElementAction(serverLevel, coop, player, profile, element, actionType, target, now);
        } else {
            SoloChainEngine.onElementAction(serverLevel, player, profile, element, actionType, target, now);
        }
    }

    public static void onReactionCompleted(
            @Nullable Player player,
            @Nullable LivingEntity target,
            @Nullable Element auraElement,
            @Nullable Element triggerElement
    ) {
        if (player == null || target == null
                || player.level().isClientSide || !(player.level() instanceof ServerLevel serverLevel)) {
            return;
        }
        PlayerCombatProfile profile = PlayerCombatCapability.getOrNull(player);
        if (profile == null) {
            return;
        }
        long now = serverLevel.getGameTime();
        CoopEnsembleSession coop = ChainModeResolver.peekActiveSession(serverLevel, player, profile, now);
        if (coop == null) {
            SoloChainEngine.onReactionCompleted(serverLevel, player, profile, target, auraElement, triggerElement, now);
        }
    }

    public static void onMonsterShieldBroken(
            @Nullable Player player,
            @Nullable LivingEntity target,
            @Nullable Element shieldElement,
            @Nullable Element attackElement
    ) {
        if (player == null || target == null
                || player.level().isClientSide || !(player.level() instanceof ServerLevel serverLevel)) {
            return;
        }
        PlayerCombatProfile profile = PlayerCombatCapability.getOrNull(player);
        if (profile == null) {
            return;
        }
        long now = serverLevel.getGameTime();
        CoopEnsembleSession coop = ChainModeResolver.peekActiveSession(serverLevel, player, profile, now);
        if (coop == null) {
            SoloChainEngine.onMonsterShieldBroken(serverLevel, player, profile, target, shieldElement, attackElement, now);
        } else if (!coop.isFull()) {
            Element stripped = (shieldElement != null && !shieldElement.isPseudo()) ? shieldElement : attackElement;
            if (stripped != null && !stripped.isPseudo()) {
                coop.appendNote(new ChainNote(
                        stripped, NoteSource.SHIELD_BREAK, now, player.getUUID(), ChainModeResolver.shortTag(player)));
                if (coop.isFull()) {
                    coop.openCadenza(now + ConfigSnapshot.get().chain().cadenzaWindowTicks());
                }
                CoopChainEngine.broadcastSessionSync(serverLevel, coop, now);
            }
        }
    }

    public static void onElementBurst(@Nullable Player player, @Nullable Element element) {
        report(player, element, ElementActionType.BURST, null);
    }

    public static boolean handleSmartAction(@Nullable Player player, int aimedEntityId) {
        if (player == null || player.level().isClientSide || !(player.level() instanceof ServerLevel serverLevel)) {
            return false;
        }
        PlayerCombatProfile profile = PlayerCombatCapability.getOrNull(player);
        if (profile == null) {
            return false;
        }

        long now = serverLevel.getGameTime();
        long last = profile.lastChainRequestTick();
        if (last != PlayerCombatProfile.NEVER_TICK && now - last < ACTION_REQUEST_MIN_INTERVAL) {
            return false;
        }
        profile.setLastChainRequestTick(now);

        CoopEnsembleSession coop = ChainModeResolver.resolveSessionForSmartKey(serverLevel, player, profile, now);
        if (coop != null) {
            return CoopChainEngine.handleSmartAction(serverLevel, coop, player, profile, aimedEntityId, now);
        }
        return SoloChainEngine.handleSmartAction(serverLevel, player, profile, aimedEntityId, now);
    }

    public static boolean handleSmartAction(@Nullable Player player) {
        return handleSmartAction(player, -1);
    }

    public static void forcePushNote(Player player, Element element) {
        if (player == null || element == null || element.isPseudo()
                || player.level().isClientSide || !(player.level() instanceof ServerLevel serverLevel)) {
            return;
        }
        PlayerCombatProfile profile = PlayerCombatCapability.getOrNull(player);
        if (profile == null) {
            return;
        }
        long now = serverLevel.getGameTime();
        ConfigSnapshot.ChainSettings cfg = ConfigSnapshot.get().chain();
        ChainNote note = new ChainNote(element, NoteSource.WEAPON, now, player.getUUID(), ChainModeResolver.shortTag(player));

        CoopEnsembleSession coop = ChainModeResolver.peekActiveSession(serverLevel, player, profile, now);
        if (coop != null) {
            if (coop.isFull()) {
                coop.clearScore();
            }
            coop.appendNote(note);
            if (coop.isFull()) {
                coop.openCadenza(now + cfg.cadenzaWindowTicks());
            }
            coop.touch(now);
            CoopChainEngine.broadcastSessionSync(serverLevel, coop, now);
        } else {
            profile.forcePushSoloNote(note, now, cfg.cadenzaWindowTicks());
            syncPlayerChainState(player, profile, now);
        }
    }

    public static void setModePreference(Player player, ChainModePreference preference) {
        if (player == null || player.level().isClientSide || !(player.level() instanceof ServerLevel serverLevel)) {
            return;
        }
        PlayerCombatProfile profile = PlayerCombatCapability.getOrNull(player);
        if (profile == null) {
            return;
        }
        profile.setChainModePreference(preference);
        if (preference == ChainModePreference.SOLO_ONLY) {
            profile.setActiveCoopSessionId(null);
        }
        syncPlayerChainState(player, profile, serverLevel.getGameTime());
    }

    public static List<ChainNote> getActiveNotes(@Nullable Player player) {
        if (player == null) {
            return List.of();
        }
        PlayerCombatProfile profile = PlayerCombatCapability.getOrNull(player);
        if (profile == null) {
            return List.of();
        }
        if (player.level() instanceof ServerLevel serverLevel) {
            CoopEnsembleSession coop = ChainModeResolver.peekActiveSession(
                    serverLevel, player, profile, serverLevel.getGameTime());
            if (coop != null) {
                return coop.notes();
            }
        }
        return profile.soloNotes();
    }

    @Nullable
    public static ChordDescriptor peekCurrentChord(@Nullable Player player) {
        if (player == null) {
            return null;
        }
        PlayerCombatProfile profile = PlayerCombatCapability.getOrNull(player);
        if (profile == null) {
            return null;
        }
        long now = player.level().getGameTime();
        if (player.level() instanceof ServerLevel serverLevel) {
            CoopEnsembleSession coop = ChainModeResolver.peekActiveSession(serverLevel, player, profile, now);
            if (coop != null) {
                return ChordAnalyzer.analyze(coop.notes(), coop.isCadenzaActive(now));
            }
        }
        return ChordAnalyzer.analyze(profile.soloNotes(), profile.isSoloCadenzaActive(now));
    }

    public static void tickPlayer(Player player) {
        if (player == null || player.level().isClientSide || !(player.level() instanceof ServerLevel serverLevel)) {
            return;
        }
        PlayerCombatProfile profile = PlayerCombatCapability.getOrNull(player);
        if (profile == null) {
            return;
        }
        long now = serverLevel.getGameTime();
        ConfigSnapshot.ChainSettings cfg = ConfigSnapshot.get().chain();

        profile.expireSoloScoreIfIdle(now, cfg.noteLifetimeTicks());
        profile.tickChainCooldown();
        profile.tickFinaleBuff();

        if (profile.consumeChainSyncDirty() || now % 5 == 0) {
            syncPlayerChainState(player, profile, now);
        }
    }

    public static void syncPlayerChainState(Player player, PlayerCombatProfile profile, long now) {
        if (!(player instanceof ServerPlayer serverPlayer) || !(player.level() instanceof ServerLevel serverLevel)) {
            return;
        }
        ConfigSnapshot.ChainSettings cfg = ConfigSnapshot.get().chain();
        CoopEnsembleSession coop = ChainModeResolver.peekActiveSession(serverLevel, player, profile, now);
        LivingEntity broken = resolveBrokenTarget(serverLevel, player, profile, -1);
        int brokenId = broken != null ? broken.getId() : -1;

        if (coop != null) {
            boolean relayAvailable = !coop.notes().isEmpty()
                    && !coop.isFull()
                    && !coop.isLastContributor(player.getUUID())
                    && CoopChainEngine.canUseRelaySupport(profile, now, cfg.relaySupportCooldownTicks());
            TcdexNetwork.sendToPlayer(serverPlayer, new ChainStateSyncPacket(
                    profile.chainModePreference(),
                    true,
                    coop.participantCount(),
                    relayAvailable,
                    false,
                    coop.cadenzaRemainingTicks(now),
                    coop.notes(),
                    coop.teamConcerto(),
                    profile.chainCooldown(),
                    profile.finaleArchetype(),
                    profile.finaleLeadElement(),
                    profile.finaleCodaElement(),
                    profile.finaleStage(),
                    profile.finaleTicks(),
                    brokenId
            ));
        } else {
            TcdexNetwork.sendToPlayer(serverPlayer, new ChainStateSyncPacket(
                    profile.chainModePreference(),
                    false,
                    1,
                    false,
                    profile.isSwapWindowActive(now),
                    profile.soloCadenzaRemainingTicks(now),
                    profile.soloNotes(),
                    profile.soloConcerto(),
                    profile.chainCooldown(),
                    profile.finaleArchetype(),
                    profile.finaleLeadElement(),
                    profile.finaleCodaElement(),
                    profile.finaleStage(),
                    profile.finaleTicks(),
                    brokenId
            ));
        }
    }

    @Nullable
    static LivingEntity resolveBrokenTarget(
            ServerLevel level, Player player, PlayerCombatProfile profile, int aimedEntityId
    ) {
        if (aimedEntityId >= 0 && level.getEntity(aimedEntityId) instanceof LivingEntity aimed
                && isValidEnemy(player, aimed, FINISHER_MAX_REACH_SQR)
                && ElementalEntityAccess.of(aimed).isBroken()) {
            return aimed;
        }
        LivingEntity focused = resolveFocusOnly(level, player, profile, FINISHER_MAX_REACH_SQR);
        if (focused != null && ElementalEntityAccess.of(focused).isBroken()) {
            return focused;
        }
        AABB box = player.getBoundingBox().inflate(8.0);
        LivingEntity closest = null;
        double bestDistSqr = Double.MAX_VALUE;
        for (LivingEntity candidate : level.getEntitiesOfClass(LivingEntity.class, box,
                e -> e != player && e.isAlive() && !(e instanceof Player))) {
            if (!ElementalEntityAccess.of(candidate).isBroken()) {
                continue;
            }
            double d = candidate.distanceToSqr(player);
            if (d < bestDistSqr) {
                bestDistSqr = d;
                closest = candidate;
            }
        }
        return closest;
    }

    @Nullable
    static LivingEntity resolveTargetEntity(
            ServerLevel level, Player player, PlayerCombatProfile profile, int aimedEntityId, double maxReach
    ) {
        double maxReachSqr = maxReach * maxReach;
        if (aimedEntityId >= 0 && level.getEntity(aimedEntityId) instanceof LivingEntity aimed
                && isValidEnemy(player, aimed, maxReachSqr)) {
            return aimed;
        }
        return resolveFocusOnly(level, player, profile, maxReachSqr);
    }

    @Nullable
    private static LivingEntity resolveFocusOnly(
            ServerLevel level, Player player, PlayerCombatProfile profile, double maxReachSqr
    ) {
        if (profile.focusTargetEntityId() == PlayerCombatProfile.NO_FOCUS_ENTITY) {
            return null;
        }
        if (!(level.getEntity(profile.focusTargetEntityId()) instanceof LivingEntity living)) {
            return null;
        }
        UUID expected = profile.focusTargetUuid();
        if (expected != null && !expected.equals(living.getUUID())) {
            return null;
        }
        return isValidEnemy(player, living, maxReachSqr) ? living : null;
    }

    private static boolean isValidEnemy(Player player, LivingEntity entity, double maxReachSqr) {
        return entity != player && !(entity instanceof Player)
                && entity.isAlive() && !entity.isRemoved()
                && entity.distanceToSqr(player) <= maxReachSqr;
    }

    static void sendFeedback(Player player, Component text, int color, int kind) {
        if (player instanceof ServerPlayer serverPlayer) {
            TcdexNetwork.sendToPlayer(serverPlayer, new ChainFeedbackPacket(text, color, kind));
        }
    }

    static int foldFinaleDuration(Player player, int initial) {
        if (!ToolBridge.isActive()) {
            return initial;
        }
        ToolBridge bridge = ToolBridge.get();
        int cur = initial;
        for (ItemStack tool : bridge.heldUsableTools(player)) {
            cur = bridge.modifyFinaleBuffDuration(tool, cur);
        }
        return Math.max(20, cur);
    }

    static int foldCooldown(Player player, int initial) {
        if (!ToolBridge.isActive()) {
            return initial;
        }
        ToolBridge bridge = ToolBridge.get();
        int cur = initial;
        for (ItemStack tool : bridge.heldUsableTools(player)) {
            cur = bridge.modifyChordCooldown(tool, cur);
        }
        return Math.max(0, cur);
    }

    static void dispatchToolChordRelease(Player player, ChordDescriptor chord, @Nullable LivingEntity center) {
        if (!ToolBridge.isActive()) {
            return;
        }
        ToolBridge bridge = ToolBridge.get();
        for (ItemStack tool : bridge.heldUsableTools(player)) {
            bridge.onChordRelease(tool, player, chord, center);
        }
    }

    static void dispatchToolFinisher(Player player, LivingEntity target, ChordDescriptor chord) {
        if (!ToolBridge.isActive()) {
            return;
        }
        ToolBridge bridge = ToolBridge.get();
        for (ItemStack tool : bridge.heldUsableTools(player)) {
            bridge.onChainFinisher(tool, player, target, chord);
        }
    }
}
