package org.tp.tcdex.domain.chain;

import net.minecraft.server.level.ServerLevel;
import net.minecraft.world.entity.LivingEntity;
import net.minecraft.world.entity.player.Player;
import net.minecraft.world.phys.AABB;
import net.minecraft.world.phys.Vec3;
import org.tp.tcdex.api.chain.ChainModePreference;
import org.tp.tcdex.api.chain.ChainNote;
import org.tp.tcdex.core.config.ConfigSnapshot;
import org.tp.tcdex.state.player.PlayerCombatCapability;
import org.tp.tcdex.state.player.PlayerCombatProfile;
import org.tp.tcdex.state.world.CoopEnsembleSession;
import org.tp.tcdex.state.world.LevelCombatCapability;
import org.tp.tcdex.state.world.LevelCombatWorld;

import javax.annotation.Nullable;
import java.util.ArrayList;
import java.util.List;
import java.util.UUID;

/**
 * 单人独奏 / 多人战团合奏动态战场分流器。
 *
 * <p>核心原则：
 * 1. 若玩家锁定 {@link ChainModePreference#SOLO_ONLY}，始终运行单人独奏引擎；
 * 2. 默认 {@link ChainModePreference#AUTO} 下，仅当战场半径内存在真正参战（或主动按键响应）的友方玩家时，
 *    才无缝建团或升格为 {@link CoopEnsembleSession}，挂机队友绝不阻塞单人连携。</p>
 */
public final class ChainModeResolver {

    private static final long ACTIVE_COMBAT_WINDOW_TICKS = 160L;

    private ChainModeResolver() {
    }

    public static boolean areFriendly(@Nullable Player a, @Nullable Player b) {
        if (a == null || b == null || a == b || !b.isAlive() || b.isSpectator()) {
            return false;
        }
        return a.getTeam() == null || b.getTeam() == null || a.isAlliedTo(b);
    }

    @Nullable
    public static Player findPlayer(ServerLevel level, @Nullable UUID uuid) {
        if (uuid == null) {
            return null;
        }
        Player p = level.getPlayerByUUID(uuid);
        if (p != null) {
            return p;
        }
        return level.getEntity(uuid) instanceof Player ep ? ep : null;
    }

    public static String shortTag(Player player) {
        String raw = player.getScoreboardName();
        if (raw == null || raw.isBlank()) {
            raw = player.getName().getString();
        }
        String trimmed = raw.trim();
        if (trimmed.isEmpty()) {
            return "P";
        }
        int end = trimmed.offsetByCodePoints(0, Math.min(3, trimmed.codePointCount(0, trimmed.length())));
        return trimmed.substring(0, end);
    }

    public static List<Player> findActiveCoopAllies(
            ServerLevel level, Player self, PlayerCombatProfile selfProfile, Vec3 anchorPos, long now
    ) {
        double radius = ConfigSnapshot.get().chain().coopScanRadius();
        AABB box = new AABB(anchorPos, anchorPos).inflate(radius);
        boolean forceCoop = selfProfile.chainModePreference() == ChainModePreference.COOP_ONLY;

        List<Player> allies = new ArrayList<>();
        for (Player other : level.getEntitiesOfClass(Player.class, box)) {
            if (!areFriendly(self, other)) {
                continue;
            }
            PlayerCombatProfile otherProf = PlayerCombatCapability.getOrNull(other);
            if (otherProf == null || otherProf.chainModePreference() == ChainModePreference.SOLO_ONLY) {
                continue;
            }
            boolean otherActive = forceCoop
                    || otherProf.chainModePreference() == ChainModePreference.COOP_ONLY
                    || otherProf.activeCoopSessionId() != null
                    || !otherProf.soloNotes().isEmpty()
                    || isRecentlyFighting(otherProf, now);
            if (otherActive) {
                allies.add(other);
            }
        }
        return allies;
    }

    private static boolean isRecentlyFighting(PlayerCombatProfile profile, long now) {
        if (profile.lastAttackTick() != PlayerCombatProfile.NEVER_TICK
                && now - profile.lastAttackTick() <= ACTIVE_COMBAT_WINDOW_TICKS) {
            return true;
        }
        return profile.lastChainActionTick() != PlayerCombatProfile.NEVER_TICK
                && now - profile.lastChainActionTick() <= ACTIVE_COMBAT_WINDOW_TICKS;
    }

    /**
     * 在元素行动发生时判定应路由至现有/新建多人合奏会话，还是留在本机单人谱面。
     */
    @Nullable
    public static CoopEnsembleSession resolveSessionForAction(
            ServerLevel level,
            Player player,
            PlayerCombatProfile profile,
            @Nullable LivingEntity target,
            long now
    ) {
        if (profile.chainModePreference() == ChainModePreference.SOLO_ONLY) {
            profile.setActiveCoopSessionId(null);
            return null;
        }
        LevelCombatWorld world = LevelCombatCapability.get(level).orElse(null);
        if (world == null) {
            return null;
        }

        ConfigSnapshot.ChainSettings cfg = ConfigSnapshot.get().chain();
        double scanRadius = cfg.coopScanRadius();
        Vec3 anchor = (target != null && !(target instanceof Player)) ? target.position() : player.position();

        // 1. 已绑定的活跃合奏会话
        UUID currentSessionId = profile.activeCoopSessionId();
        if (currentSessionId != null) {
            CoopEnsembleSession bound = world.findSessionById(currentSessionId);
            if (bound != null && !bound.isExpired(now, cfg.noteLifetimeTicks())
                    && bound.anchorPos().distanceToSqr(anchor) <= (scanRadius * 1.5) * (scanRadius * 1.5)) {
                return bound;
            }
            profile.setActiveCoopSessionId(null);
        }

        // 2. 战场附近已有的友方合奏会话
        CoopEnsembleSession nearbySession = findFriendlyNearbySession(level, world, player, anchor, scanRadius, now, cfg.noteLifetimeTicks());
        if (nearbySession != null) {
            profile.clearSoloScore();
            nearbySession.addParticipant(player.getUUID());
            profile.setActiveCoopSessionId(nearbySession.sessionId());
            return nearbySession;
        }

        // 3. 扫描参战友军：若存在 >=1 名活跃友军，新建战团合奏会话并无缝迁移先手独奏音符
        List<Player> allies = findActiveCoopAllies(level, player, profile, anchor, now);
        if (allies.isEmpty()) {
            return null;
        }

        CoopEnsembleSession created = new CoopEnsembleSession(anchor, now);
        world.addCoopSession(created);

        // 若某位友军刚刚在独奏态打出了起手音符，优先将其迁移为合奏第 I~III 槽并开启接力窗
        Player migratedOwner = null;
        for (Player ally : allies) {
            PlayerCombatProfile allyProf = PlayerCombatCapability.getOrNull(ally);
            if (allyProf != null && !allyProf.soloNotes().isEmpty()) {
                migrateSoloNotesToSession(ally, allyProf, created, now, cfg.relayWindowTicks());
                migratedOwner = ally;
                break;
            }
        }
        if (migratedOwner == null && !profile.soloNotes().isEmpty()) {
            migrateSoloNotesToSession(player, profile, created, now, cfg.relayWindowTicks());
        } else {
            profile.clearSoloScore();
        }

        created.addParticipant(player);
        profile.setActiveCoopSessionId(created.sessionId());
        for (Player ally : allies) {
            PlayerCombatProfile allyProf = PlayerCombatCapability.getOrNull(ally);
            if (allyProf != null) {
                created.addParticipant(ally);
                allyProf.setActiveCoopSessionId(created.sessionId());
            }
        }
        return created;
    }

    /**
     * 在玩家按下智能单键 {@code C} 时解析合奏会话（支持队友按 {@code C} 主动响应单人起手音符升格为合奏！）。
     */
    @Nullable
    public static CoopEnsembleSession resolveSessionForSmartKey(
            ServerLevel level, Player player, PlayerCombatProfile profile, long now
    ) {
        if (profile.chainModePreference() == ChainModePreference.SOLO_ONLY) {
            return null;
        }
        LevelCombatWorld world = LevelCombatCapability.get(level).orElse(null);
        if (world == null) {
            return null;
        }
        ConfigSnapshot.ChainSettings cfg = ConfigSnapshot.get().chain();
        double scanRadius = cfg.coopScanRadius();

        UUID sessionId = profile.activeCoopSessionId();
        if (sessionId != null) {
            CoopEnsembleSession bound = world.findSessionById(sessionId);
            if (bound != null && !bound.isExpired(now, cfg.noteLifetimeTicks())) {
                return bound;
            }
            profile.setActiveCoopSessionId(null);
        }

        CoopEnsembleSession existing = findFriendlyNearbySession(
                level, world, player, player.position(), scanRadius, now, cfg.noteLifetimeTicks());
        if (existing != null) {
            profile.clearSoloScore();
            existing.addParticipant(player.getUUID());
            profile.setActiveCoopSessionId(existing.sessionId());
            return existing;
        }

        // 若本机无满谱可放，但附近友军刚打出 1~3 个独奏音符，按 C 立即将其升格为合奏并发起支援接力！
        if (profile.soloNotes().size() < 2) {
            AABB box = player.getBoundingBox().inflate(scanRadius);
            for (Player ally : level.getEntitiesOfClass(Player.class, box)) {
                if (!areFriendly(player, ally)) {
                    continue;
                }
                PlayerCombatProfile allyProf = PlayerCombatCapability.getOrNull(ally);
                if (allyProf == null || allyProf.chainModePreference() == ChainModePreference.SOLO_ONLY) {
                    continue;
                }
                if (!allyProf.soloNotes().isEmpty() && allyProf.soloNotes().size() < CoopEnsembleSession.MAX_NOTES) {
                    CoopEnsembleSession promoted = new CoopEnsembleSession(ally.position(), now);
                    world.addCoopSession(promoted);
                    migrateSoloNotesToSession(ally, allyProf, promoted, now, cfg.relayWindowTicks());
                    if (allyProf.focusTargetEntityId() != PlayerCombatProfile.NO_FOCUS_ENTITY) {
                        promoted.setFocusTargetEntityId(allyProf.focusTargetEntityId());
                        if (level.getEntity(allyProf.focusTargetEntityId()) instanceof LivingEntity focusLiving
                                && focusLiving.isAlive()) {
                            promoted.setAnchorPos(focusLiving.position());
                        }
                    }
                    promoted.addParticipant(ally);
                    promoted.addParticipant(player);
                    allyProf.setActiveCoopSessionId(promoted.sessionId());
                    profile.clearSoloScore();
                    profile.setActiveCoopSessionId(promoted.sessionId());
                    return promoted;
                }
            }
        }
        return null;
    }

    @Nullable
    public static CoopEnsembleSession peekActiveSession(ServerLevel level, Player player, PlayerCombatProfile profile, long now) {
        if (profile.chainModePreference() == ChainModePreference.SOLO_ONLY) {
            return null;
        }
        LevelCombatWorld world = LevelCombatCapability.get(level).orElse(null);
        if (world == null) {
            return null;
        }
        int lifetime = ConfigSnapshot.get().chain().noteLifetimeTicks();
        UUID sessionId = profile.activeCoopSessionId();
        if (sessionId != null) {
            CoopEnsembleSession bound = world.findSessionById(sessionId);
            if (bound != null && !bound.isExpired(now, lifetime)) {
                return bound;
            }
        }
        return null;
    }

    @Nullable
    private static CoopEnsembleSession findFriendlyNearbySession(
            ServerLevel level, LevelCombatWorld world, Player self,
            Vec3 pos, double radius, long now, int lifetimeTicks
    ) {
        double maxDistSqr = radius * radius;
        for (CoopEnsembleSession session : world.mutableCoopSessions()) {
            if (session.isExpired(now, lifetimeTicks)) {
                continue;
            }
            if (!session.participants().contains(self.getUUID())
                    && session.anchorPos().distanceToSqr(pos) > maxDistSqr) {
                continue;
            }
            boolean hasFriendlyMember = false;
            for (UUID memberId : session.participants()) {
                if (memberId.equals(self.getUUID())) {
                    hasFriendlyMember = true;
                    break;
                }
                Player other = findPlayer(level, memberId);
                if (other != null && areFriendly(self, other)) {
                    hasFriendlyMember = true;
                    break;
                }
            }
            if (hasFriendlyMember) {
                return session;
            }
        }
        return null;
    }

    private static void migrateSoloNotesToSession(
            Player owner, PlayerCombatProfile ownerProf, CoopEnsembleSession session, long now, int relayWindowTicks
    ) {
        String tag = shortTag(owner);
        List<ChainNote> notes = ownerProf.soloNotes();
        int limit = Math.min(notes.size(), CoopEnsembleSession.MAX_NOTES - 1);
        for (int i = 0; i < limit; i++) {
            ChainNote old = notes.get(i);
            session.appendNote(new ChainNote(old.element(), old.source(), old.createdTick(), owner.getUUID(), tag));
        }
        ownerProf.clearSoloScore();
        session.openRelayWindow(owner.getUUID(), now + relayWindowTicks);
        session.touch(now);
    }
}
