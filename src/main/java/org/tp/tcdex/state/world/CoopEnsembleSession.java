package org.tp.tcdex.state.world;

import net.minecraft.world.entity.player.Player;
import net.minecraft.world.phys.Vec3;
import org.tp.tcdex.api.chain.ChainNote;
import org.tp.tcdex.state.player.PlayerCombatProfile;

import javax.annotation.Nullable;
import java.lang.ref.WeakReference;
import java.util.ArrayList;
import java.util.Collections;
import java.util.HashMap;
import java.util.LinkedHashSet;
import java.util.List;
import java.util.Map;
import java.util.Set;
import java.util.UUID;

/**
 * 维度级多人战团合奏会话（挂载于 {@link LevelCombatWorld}，随维度卸载自动回收，零跨世界静态残留）。
 */
public final class CoopEnsembleSession {

    public static final int MAX_SLOTS = 4;
    public static final int MAX_NOTES = MAX_SLOTS;
    public static final int MAX_PARTICIPANTS = 8;
    public static final float MAX_CONCERTO = 100.0f;

    private final UUID sessionId;
    private Vec3 anchor;
    private final Set<UUID> participants = new LinkedHashSet<>();
    private final Map<UUID, WeakReference<Player>> participantRefs = new HashMap<>();
    private final List<ChainNote> notes = new ArrayList<>(MAX_SLOTS);
    private float teamConcerto;
    @Nullable
    private UUID lastContributorUuid;
    private long relayWindowUntil = PlayerCombatProfile.NEVER_TICK;
    private long cadenzaUntil = PlayerCombatProfile.NEVER_TICK;
    private int cooldownTicks;
    private int focusEntityId = PlayerCombatProfile.NO_FOCUS_ENTITY;
    @Nullable
    private UUID focusEntityUuid;
    private long lastActivityTick;
    private boolean syncDirty = true;

    public CoopEnsembleSession(Vec3 anchor, long now) {
        this(UUID.randomUUID(), anchor, now);
    }

    public CoopEnsembleSession(UUID sessionId, Vec3 anchor, long now) {
        this.sessionId = sessionId;
        this.anchor = anchor;
        this.lastActivityTick = now;
    }

    public UUID sessionId() {
        return sessionId;
    }

    public Vec3 anchor() {
        return anchor;
    }

    public Vec3 anchorPos() {
        return anchor;
    }

    public void setAnchor(Vec3 anchor) {
        if (anchor != null) {
            this.anchor = anchor;
        }
    }

    public void setAnchorPos(Vec3 anchor) {
        setAnchor(anchor);
    }

    public Set<UUID> participantsView() {
        return Collections.unmodifiableSet(participants);
    }

    public Set<UUID> participants() {
        return participantsView();
    }

    public int participantCount() {
        return Math.max(1, participants.size());
    }

    public void addParticipant(UUID playerUuid) {
        if (playerUuid == null) {
            return;
        }
        if (participants.contains(playerUuid) || participants.size() < MAX_PARTICIPANTS) {
            if (participants.add(playerUuid)) {
                this.syncDirty = true;
            }
        }
    }

    public void addParticipant(@Nullable Player player) {
        if (player == null) {
            return;
        }
        addParticipant(player.getUUID());
        participantRefs.put(player.getUUID(), new WeakReference<>(player));
    }

    @Nullable
    public Player resolveCachedPlayer(@Nullable UUID uuid) {
        if (uuid == null) {
            return null;
        }
        WeakReference<Player> ref = participantRefs.get(uuid);
        return ref != null ? ref.get() : null;
    }

    public List<ChainNote> notesView() {
        return Collections.unmodifiableList(notes);
    }

    public List<ChainNote> notes() {
        return notesView();
    }

    public int noteCount() {
        return notes.size();
    }

    public boolean isFull() {
        return notes.size() >= MAX_SLOTS;
    }

    public boolean appendNote(ChainNote note) {
        if (note == null || notes.size() >= MAX_SLOTS) {
            return false;
        }
        notes.add(note);
        if (note.contributorUuid() != null) {
            this.lastContributorUuid = note.contributorUuid();
            addParticipant(note.contributorUuid());
        }
        this.syncDirty = true;
        return true;
    }

    public void clearScore() {
        notes.clear();
        teamConcerto = 0.0f;
        lastContributorUuid = null;
        relayWindowUntil = PlayerCombatProfile.NEVER_TICK;
        cadenzaUntil = PlayerCombatProfile.NEVER_TICK;
        syncDirty = true;
    }

    public void pushNote(ChainNote note, long now, int cadenzaWindowTicks) {
        if (note == null) {
            return;
        }
        boolean wasFull = notes.size() >= MAX_SLOTS;
        if (notes.size() < MAX_SLOTS) {
            notes.add(note);
        } else if (note.isHighlighted()) {
            notes.remove(0);
            notes.add(note);
        } else {
            notes.set(MAX_SLOTS - 1, notes.get(MAX_SLOTS - 1).withRefreshedTick(now));
        }
        if (note.contributorUuid() != null) {
            this.lastContributorUuid = note.contributorUuid();
            addParticipant(note.contributorUuid());
        }
        if (!wasFull && notes.size() >= MAX_SLOTS) {
            this.cadenzaUntil = now + cadenzaWindowTicks;
        }
        this.lastActivityTick = now;
        this.syncDirty = true;
    }

    public boolean pruneExpiredNotes(long now, int noteLifetimeTicks) {
        boolean removed = notes.removeIf(n -> now - n.createdTick() > noteLifetimeTicks);
        if (removed) {
            if (notes.isEmpty()) {
                this.lastContributorUuid = null;
                this.relayWindowUntil = PlayerCombatProfile.NEVER_TICK;
                this.cadenzaUntil = PlayerCombatProfile.NEVER_TICK;
            }
            this.syncDirty = true;
        }
        return removed;
    }

    public float teamConcerto() {
        return teamConcerto;
    }

    public void setTeamConcerto(float value) {
        float clamped = Math.max(0.0f, Math.min(MAX_CONCERTO, value));
        if (Math.abs(clamped - this.teamConcerto) > 0.01f) {
            this.teamConcerto = clamped;
            this.syncDirty = true;
        }
    }

    public float addTeamConcerto(float delta) {
        if (!Float.isNaN(delta) && delta > 0.0f) {
            setTeamConcerto(this.teamConcerto + delta);
        }
        return this.teamConcerto;
    }

    @Nullable
    public UUID lastContributorUuid() {
        return lastContributorUuid;
    }

    public void setLastContributorUuid(@Nullable UUID uuid) {
        this.lastContributorUuid = uuid;
    }

    public boolean isLastContributor(@Nullable UUID uuid) {
        return uuid != null && uuid.equals(lastContributorUuid);
    }

    public long relayWindowUntil() {
        return relayWindowUntil;
    }

    public void setRelayWindowUntil(long tick) {
        this.relayWindowUntil = tick;
        this.syncDirty = true;
    }

    public void openRelayWindow(@Nullable UUID contributor, long untilTick) {
        this.lastContributorUuid = contributor;
        this.relayWindowUntil = untilTick;
        this.syncDirty = true;
    }

    public boolean isRelayWindowOpen(long now) {
        return relayWindowUntil != PlayerCombatProfile.NEVER_TICK && relayWindowUntil > now && !notes.isEmpty() && !isFull();
    }

    public long cadenzaUntil() {
        return cadenzaUntil;
    }

    public void setCadenzaUntil(long tick) {
        this.cadenzaUntil = tick;
        this.syncDirty = true;
    }

    public void openCadenza(long untilTick) {
        this.cadenzaUntil = untilTick;
        this.syncDirty = true;
    }

    public boolean isCadenzaActive(long now) {
        return isFull() && cadenzaUntil != PlayerCombatProfile.NEVER_TICK && cadenzaUntil > now;
    }

    public int cadenzaRemainingTicks(long now) {
        return isCadenzaActive(now) ? (int) Math.max(0L, cadenzaUntil - now) : 0;
    }

    public int cooldownTicks() {
        return cooldownTicks;
    }

    public void setCooldownTicks(int ticks) {
        this.cooldownTicks = Math.max(0, ticks);
        this.syncDirty = true;
    }

    public void tickCooldown() {
        if (cooldownTicks > 0) {
            cooldownTicks--;
            if (cooldownTicks == 0) {
                syncDirty = true;
            }
        }
    }

    public int focusEntityId() {
        return focusEntityId;
    }

    public int focusTargetEntityId() {
        return focusEntityId;
    }

    public void setFocusTargetEntityId(int entityId) {
        this.focusEntityId = entityId;
    }

    @Nullable
    public UUID focusEntityUuid() {
        return focusEntityUuid;
    }

    public void setFocusTarget(int entityId, @Nullable UUID uuid) {
        this.focusEntityId = entityId;
        this.focusEntityUuid = uuid;
    }

    public long lastActivityTick() {
        return lastActivityTick;
    }

    public void markActivity(long now) {
        this.lastActivityTick = now;
    }

    public void touch(long now) {
        this.lastActivityTick = now;
    }

    public boolean isExpired(long now, int lifetimeTicks) {
        if (isCadenzaActive(now)) {
            return false;
        }
        return now - lastActivityTick > lifetimeTicks;
    }

    public void resetAfterFinale(int cooldown, long now) {
        notes.clear();
        teamConcerto = 0.0f;
        lastContributorUuid = null;
        relayWindowUntil = PlayerCombatProfile.NEVER_TICK;
        cadenzaUntil = PlayerCombatProfile.NEVER_TICK;
        cooldownTicks = Math.max(0, cooldown);
        lastActivityTick = now;
        syncDirty = true;
    }

    public boolean consumeSyncDirty() {
        if (syncDirty) {
            syncDirty = false;
            return true;
        }
        return false;
    }

    public void markSyncDirty() {
        this.syncDirty = true;
    }
}
