package org.tp.tcdex.state.player;

import net.minecraft.nbt.CompoundTag;
import net.minecraft.nbt.ListTag;
import net.minecraft.nbt.StringTag;
import net.minecraft.nbt.Tag;
import org.tp.tcdex.api.artifact.ArtifactStat;
import org.tp.tcdex.api.chain.ChainModePreference;
import org.tp.tcdex.api.chain.ChainNote;
import org.tp.tcdex.api.chain.ChordArchetype;
import org.tp.tcdex.api.chain.NoteSource;
import org.tp.tcdex.api.element.Element;
import org.tp.tcdex.api.element.ElementRegistry;

import javax.annotation.Nullable;
import java.util.ArrayList;
import java.util.Collections;
import java.util.EnumMap;
import java.util.HashMap;
import java.util.LinkedHashSet;
import java.util.List;
import java.util.Map;
import java.util.Set;
import java.util.UUID;

/**
 * 单一统一的玩家战斗与成长状态档案（替代旧版分散 Capability、裸 persistentData 键与静态 UUID 缓存）。
 */
public final class PlayerCombatProfile {

    public static final int NO_FOCUS_ENTITY = -1;
    public static final long NEVER_TICK = Long.MIN_VALUE;
    public static final float MAX_ENERGY = 100.0f;
    public static final float MAX_TRANSCENDENCE = 100.0f;
    public static final int MAX_SOLO_NOTES = 4;
    public static final float MAX_CONCERTO = 100.0f;

    // 1. 命运2 脱战护盾
    private float overshield;
    private long lastHurtTick = NEVER_TICK;
    private long lastAttackTick = NEVER_TICK;

    // 2. 元素能量与充能效率
    private float elementEnergy;
    private float baseRechargeEfficiency = 1.0f;
    private String lastElementId = "";
    private long lastBurstTick = NEVER_TICK;

    // 3. 超越（光/暗双槽）
    private float transLight;
    private float transDark;
    private long transActiveUntil = NEVER_TICK;

    // 4. 主/副元素亲和
    @Nullable
    private Element primaryAffinity;
    private final List<Element> secondaryAffinities = new ArrayList<>(2);

    // 5. 标量元素精通 & 元素精通树
    private int baseMastery;
    private final Map<String, Float> masteryXp = new HashMap<>();
    private final Map<String, LinkedHashSet<String>> unlockedMasteryNodes = new HashMap<>();

    // 6. 原命连携 v3（单人独奏轨 + 多人战团合奏会话引用 + 终章余韵 Buff）
    private ChainModePreference chainModePreference = ChainModePreference.AUTO;
    private final List<ChainNote> soloNotes = new ArrayList<>(MAX_SOLO_NOTES);
    private float soloConcerto;
    @Nullable
    private Element lastWeaponNoteElement;
    private long swapWindowUntil = NEVER_TICK;
    private long soloCadenzaUntil = NEVER_TICK;
    private int chainCooldown;
    private int focusTargetEntityId = NO_FOCUS_ENTITY;
    @Nullable
    private UUID focusTargetUuid;
    private long lastChainActionTick = NEVER_TICK;
    private long lastChainRequestTick = NEVER_TICK;
    private long lastReactionNoteTick = NEVER_TICK;
    private long lastAmbientNoteTick = NEVER_TICK;
    private long lastRelaySupportTick = NEVER_TICK;

    @Nullable
    private ChordArchetype finaleArchetype;
    @Nullable
    private Element finaleLeadElement;
    @Nullable
    private Element finaleCodaElement;
    private int finaleStage;
    private int finaleTicks;

    // 7. 玩家反应开关修正
    private final Set<String> disabledReactions = new LinkedHashSet<>();

    // 8. 玩家级词条短时状态（急切刀锋等）
    private long eagerBuffUntil = NEVER_TICK;
    private long eagerCooldownUntil = NEVER_TICK;

    // ===== 会话瞬态缓存（随 Player 实例销毁自然回收，绝不造成静态 UUID 泄漏） =====
    @Nullable
    private transient Float cachedShieldRegenRate;
    private transient long artifactCacheTick = NEVER_TICK;
    private final transient EnumMap<ArtifactStat, Float> artifactStatCache = new EnumMap<>(ArtifactStat.class);
    @Nullable
    private transient UUID activeCoopSessionId;
    private transient long lastPursuitTick = NEVER_TICK;
    private transient long warBannerCacheTick = NEVER_TICK;
    private transient int warBannerStacks;
    private transient boolean hudDirty = true;
    private transient boolean chainSyncDirty = true;

    // ===== 1. 玩家护盾 =====

    public float overshield() {
        return overshield;
    }

    public void setOvershield(float value, float maxOvershield) {
        this.overshield = Math.max(0.0f, Math.min(Math.max(0.0f, maxOvershield), value));
        this.hudDirty = true;
    }

    public long lastHurtTick() {
        return lastHurtTick;
    }

    public void setLastHurtTick(long tick) {
        this.lastHurtTick = tick;
        this.cachedShieldRegenRate = null;
    }

    public long lastAttackTick() {
        return lastAttackTick;
    }

    public void setLastAttackTick(long tick) {
        this.lastAttackTick = tick;
        this.cachedShieldRegenRate = null;
    }

    @Nullable
    public Float cachedShieldRegenRate() {
        return cachedShieldRegenRate;
    }

    public void setCachedShieldRegenRate(@Nullable Float rate) {
        this.cachedShieldRegenRate = rate;
    }

    // ===== 2. 元素能量 =====

    public float elementEnergy() {
        return elementEnergy;
    }

    public void setElementEnergy(float value) {
        if (!Float.isNaN(value)) {
            this.elementEnergy = Math.max(0.0f, Math.min(MAX_ENERGY, value));
            this.hudDirty = true;
        }
    }

    public float baseRechargeEfficiency() {
        return baseRechargeEfficiency;
    }

    public void setBaseRechargeEfficiency(float value) {
        if (!Float.isNaN(value)) {
            this.baseRechargeEfficiency = Math.max(0.1f, value);
            this.hudDirty = true;
        }
    }

    public String lastElementId() {
        return lastElementId;
    }

    public void setLastElementId(@Nullable String id) {
        this.lastElementId = id == null ? "" : id;
        this.hudDirty = true;
    }

    public long lastBurstTick() {
        return lastBurstTick;
    }

    public void setLastBurstTick(long tick) {
        this.lastBurstTick = tick;
    }

    // ===== 3. 超越 =====

    public float transLight() {
        return transLight;
    }

    public void setTransLight(float value) {
        if (!Float.isNaN(value)) {
            this.transLight = Math.max(0.0f, Math.min(MAX_TRANSCENDENCE, value));
            this.hudDirty = true;
        }
    }

    public float transDark() {
        return transDark;
    }

    public void setTransDark(float value) {
        if (!Float.isNaN(value)) {
            this.transDark = Math.max(0.0f, Math.min(MAX_TRANSCENDENCE, value));
            this.hudDirty = true;
        }
    }

    public long transActiveUntil() {
        return transActiveUntil;
    }

    public void setTransActiveUntil(long tick) {
        this.transActiveUntil = tick;
        this.hudDirty = true;
    }

    public boolean isTranscendenceActive(long now) {
        return transActiveUntil != NEVER_TICK && transActiveUntil > now;
    }

    public int transcendenceRemainingTicks(long now) {
        return isTranscendenceActive(now) ? (int) Math.max(0L, transActiveUntil - now) : 0;
    }

    // ===== 4. 元素亲和 =====

    @Nullable
    public Element primaryAffinity() {
        return primaryAffinity;
    }

    public void setPrimaryAffinity(@Nullable Element element) {
        this.primaryAffinity = element;
        if (element != null) {
            secondaryAffinities.remove(element);
        }
        this.hudDirty = true;
    }

    public List<Element> secondaryAffinities() {
        return Collections.unmodifiableList(secondaryAffinities);
    }

    public void setSecondaryAffinities(@Nullable List<Element> elements) {
        secondaryAffinities.clear();
        if (elements != null) {
            for (Element element : elements) {
                if (element != null
                        && !element.equals(primaryAffinity)
                        && !secondaryAffinities.contains(element)
                        && secondaryAffinities.size() < 2) {
                    secondaryAffinities.add(element);
                }
            }
        }
        this.hudDirty = true;
    }

    // ===== 5. 标量精通与精通树 =====

    public int baseMastery() {
        return baseMastery;
    }

    public void setBaseMastery(int value) {
        this.baseMastery = Math.max(0, value);
    }

    public float getMasteryXp(Element element) {
        if (element == null) {
            return 0.0f;
        }
        return masteryXp.getOrDefault(element.id(), 0.0f);
    }

    public void setMasteryXp(Element element, float xp) {
        if (element == null || Float.isNaN(xp)) {
            return;
        }
        float clamped = Math.max(0.0f, xp);
        if (clamped <= 0.0f) {
            masteryXp.remove(element.id());
        } else {
            masteryXp.put(element.id(), clamped);
        }
    }

    public Set<String> getUnlockedNodes(Element element) {
        if (element == null) {
            return Set.of();
        }
        Set<String> set = unlockedMasteryNodes.get(element.id());
        return set == null ? Set.of() : Collections.unmodifiableSet(set);
    }

    public void addUnlockedNode(Element element, String nodeId) {
        if (element == null || nodeId == null || nodeId.isBlank()) {
            return;
        }
        unlockedMasteryNodes
                .computeIfAbsent(element.id(), k -> new LinkedHashSet<>())
                .add(nodeId.trim());
    }

    public void resetMasteryTree(Element element) {
        if (element != null) {
            masteryXp.remove(element.id());
            unlockedMasteryNodes.remove(element.id());
        }
    }

    // ===== 6. 原命连携 v3（双轨交响谱面） =====

    public ChainModePreference chainModePreference() {
        return chainModePreference;
    }

    public void setChainModePreference(@Nullable ChainModePreference preference) {
        this.chainModePreference = preference == null ? ChainModePreference.AUTO : preference;
        this.chainSyncDirty = true;
    }

    public List<ChainNote> soloNotes() {
        return Collections.unmodifiableList(soloNotes);
    }

    /**
     * 在单人谱面未满 4 槽时写入新音符；若刚满 4/4 则开启华彩窗口。
     * 若谱面已满 4/4，则仅续期谱面活跃时间而不覆盖玩家已编织好的和弦。
     */
    public boolean tryAppendSoloNote(ChainNote note, long now, int cadenzaWindowTicks) {
        if (note == null) {
            return false;
        }
        this.lastChainActionTick = now;
        if (soloNotes.size() >= MAX_SOLO_NOTES) {
            return false;
        }
        soloNotes.add(note);
        if (soloNotes.size() >= MAX_SOLO_NOTES && soloCadenzaUntil <= now) {
            soloCadenzaUntil = now + Math.max(20, cadenzaWindowTicks);
        }
        this.chainSyncDirty = true;
        return true;
    }

    /**
     * 调试指令或强制压入音符：若已满 4 槽则滑动移除最旧音符再压入。
     */
    public void forcePushSoloNote(ChainNote note, long now, int cadenzaWindowTicks) {
        if (note == null) {
            return;
        }
        if (soloNotes.size() >= MAX_SOLO_NOTES) {
            soloNotes.remove(0);
        }
        soloNotes.add(note);
        this.lastChainActionTick = now;
        if (soloNotes.size() >= MAX_SOLO_NOTES) {
            soloCadenzaUntil = now + Math.max(20, cadenzaWindowTicks);
        }
        this.chainSyncDirty = true;
    }

    public boolean expireSoloScoreIfIdle(long now, int lifetimeTicks) {
        if (soloNotes.isEmpty() && soloConcerto <= 0.0f) {
            return false;
        }
        if (isSoloCadenzaActive(now)) {
            return false;
        }
        if (lastChainActionTick != NEVER_TICK && now - lastChainActionTick <= lifetimeTicks) {
            return false;
        }
        clearSoloScore();
        return true;
    }

    public void clearSoloScore() {
        if (!soloNotes.isEmpty() || soloConcerto > 0.0f || soloCadenzaUntil != NEVER_TICK || swapWindowUntil != NEVER_TICK) {
            this.chainSyncDirty = true;
        }
        soloNotes.clear();
        soloConcerto = 0.0f;
        lastWeaponNoteElement = null;
        swapWindowUntil = NEVER_TICK;
        soloCadenzaUntil = NEVER_TICK;
    }

    public float soloConcerto() {
        return soloConcerto;
    }

    public void setSoloConcerto(float value) {
        if (!Float.isNaN(value)) {
            float clamped = Math.max(0.0f, Math.min(MAX_CONCERTO, value));
            if (Math.abs(clamped - this.soloConcerto) > 0.01f) {
                this.soloConcerto = clamped;
                this.chainSyncDirty = true;
            }
        }
    }

    public float addSoloConcerto(float delta) {
        if (Float.isNaN(delta) || delta <= 0.0f) {
            return soloConcerto;
        }
        setSoloConcerto(this.soloConcerto + delta);
        return this.soloConcerto;
    }

    @Nullable
    public Element lastWeaponNoteElement() {
        return lastWeaponNoteElement;
    }

    public void setLastWeaponNoteElement(@Nullable Element element) {
        this.lastWeaponNoteElement = element;
    }

    public long swapWindowUntil() {
        return swapWindowUntil;
    }

    public void setSwapWindowUntil(long tick) {
        if (this.swapWindowUntil != tick) {
            this.swapWindowUntil = tick;
            this.chainSyncDirty = true;
        }
    }

    public boolean isSwapWindowActive(long now) {
        return swapWindowUntil != NEVER_TICK && swapWindowUntil > now;
    }

    public long soloCadenzaUntil() {
        return soloCadenzaUntil;
    }

    public void setSoloCadenzaUntil(long tick) {
        if (this.soloCadenzaUntil != tick) {
            this.soloCadenzaUntil = tick;
            this.chainSyncDirty = true;
        }
    }

    public boolean isSoloCadenzaActive(long now) {
        return soloCadenzaUntil != NEVER_TICK && soloCadenzaUntil > now;
    }

    public int soloCadenzaRemainingTicks(long now) {
        return isSoloCadenzaActive(now) ? (int) Math.max(0L, soloCadenzaUntil - now) : 0;
    }

    public int chainCooldown() {
        return chainCooldown;
    }

    public void setChainCooldown(int ticks) {
        int clamped = Math.max(0, ticks);
        if (this.chainCooldown != clamped) {
            this.chainCooldown = clamped;
            this.chainSyncDirty = true;
        }
    }

    public void tickChainCooldown() {
        if (chainCooldown > 0) {
            chainCooldown--;
            if (chainCooldown == 0) {
                this.chainSyncDirty = true;
            }
        }
    }

    public int focusTargetEntityId() {
        return focusTargetEntityId;
    }

    @Nullable
    public UUID focusTargetUuid() {
        return focusTargetUuid;
    }

    public void setFocusTarget(int entityId, @Nullable UUID uuid) {
        this.focusTargetEntityId = entityId;
        this.focusTargetUuid = uuid;
    }

    public void clearFocusTarget() {
        this.focusTargetEntityId = NO_FOCUS_ENTITY;
        this.focusTargetUuid = null;
    }

    public long lastChainActionTick() {
        return lastChainActionTick;
    }

    public void markChainAction(long now) {
        this.lastChainActionTick = now;
    }

    public long lastChainRequestTick() {
        return lastChainRequestTick;
    }

    public void setLastChainRequestTick(long tick) {
        this.lastChainRequestTick = tick;
    }

    public long lastReactionNoteTick() {
        return lastReactionNoteTick;
    }

    public void setLastReactionNoteTick(long tick) {
        this.lastReactionNoteTick = tick;
    }

    public long lastAmbientNoteTick() {
        return lastAmbientNoteTick;
    }

    public void setLastAmbientNoteTick(long tick) {
        this.lastAmbientNoteTick = tick;
    }

    public long lastRelaySupportTick() {
        return lastRelaySupportTick;
    }

    public void setLastRelaySupportTick(long tick) {
        this.lastRelaySupportTick = tick;
    }

    @Nullable
    public UUID activeCoopSessionId() {
        return activeCoopSessionId;
    }

    public void setActiveCoopSessionId(@Nullable UUID sessionId) {
        if ((this.activeCoopSessionId == null && sessionId != null)
                || (this.activeCoopSessionId != null && !this.activeCoopSessionId.equals(sessionId))) {
            this.activeCoopSessionId = sessionId;
            this.chainSyncDirty = true;
        }
    }

    @Nullable
    public ChordArchetype finaleArchetype() {
        return finaleTicks > 0 ? finaleArchetype : null;
    }

    @Nullable
    public Element finaleLeadElement() {
        return finaleTicks > 0 ? finaleLeadElement : null;
    }

    @Nullable
    public Element finaleCodaElement() {
        return finaleTicks > 0 ? finaleCodaElement : null;
    }

    public int finaleStage() {
        return finaleTicks > 0 ? finaleStage : 0;
    }

    public int finaleTicks() {
        return finaleTicks;
    }

    public boolean hasActiveFinaleBuff() {
        return finaleTicks > 0 && finaleArchetype != null;
    }

    public void applyFinaleBuff(
            ChordArchetype archetype,
            @Nullable Element leadElement,
            @Nullable Element codaElement,
            int stage,
            int durationTicks
    ) {
        if (archetype == null || durationTicks <= 0) {
            return;
        }
        this.finaleArchetype = archetype;
        this.finaleLeadElement = leadElement;
        this.finaleCodaElement = codaElement != null ? codaElement : leadElement;
        this.finaleStage = Math.max(1, Math.min(4, stage));
        this.finaleTicks = durationTicks;
        this.chainSyncDirty = true;
    }

    public void tickFinaleBuff() {
        if (finaleTicks > 0) {
            finaleTicks--;
            if (finaleTicks == 0) {
                finaleArchetype = null;
                finaleLeadElement = null;
                finaleCodaElement = null;
                finaleStage = 0;
                this.chainSyncDirty = true;
            }
        }
    }

    public void clearFinaleBuff() {
        if (finaleTicks > 0 || finaleArchetype != null) {
            this.chainSyncDirty = true;
        }
        this.finaleArchetype = null;
        this.finaleLeadElement = null;
        this.finaleCodaElement = null;
        this.finaleStage = 0;
        this.finaleTicks = 0;
    }

    public void clearAllChains() {
        clearSoloScore();
        clearFocusTarget();
        clearFinaleBuff();
        this.chainCooldown = 0;
        this.lastChainActionTick = NEVER_TICK;
        this.lastChainRequestTick = NEVER_TICK;
        this.lastReactionNoteTick = NEVER_TICK;
        this.lastAmbientNoteTick = NEVER_TICK;
        this.lastRelaySupportTick = NEVER_TICK;
        this.activeCoopSessionId = null;
        this.chainSyncDirty = true;
    }

    // ===== 7. 反应开关 =====

    public boolean isReactionEnabled(@Nullable String reactionId) {
        return reactionId == null || reactionId.isEmpty() || !disabledReactions.contains(reactionId);
    }

    public void enableReaction(@Nullable String reactionId) {
        if (reactionId != null) {
            disabledReactions.remove(reactionId);
        }
    }

    public void disableReaction(@Nullable String reactionId) {
        if (reactionId != null && !reactionId.isBlank()) {
            disabledReactions.add(reactionId.trim());
        }
    }

    public Set<String> disabledReactions() {
        return Collections.unmodifiableSet(disabledReactions);
    }

    public void clearDisabledReactions() {
        disabledReactions.clear();
    }

    // ===== 8. 急切刀锋等玩家级词条时间戳 =====

    public long eagerBuffUntil() {
        return eagerBuffUntil;
    }

    public void setEagerBuffUntil(long tick) {
        this.eagerBuffUntil = tick;
        this.hudDirty = true;
    }

    public long eagerCooldownUntil() {
        return eagerCooldownUntil;
    }

    public void setEagerCooldownUntil(long tick) {
        this.eagerCooldownUntil = tick;
        this.hudDirty = true;
    }

    // ===== 会话瞬态缓存读写 =====

    public long artifactCacheTick() {
        return artifactCacheTick;
    }

    public void setArtifactCacheTick(long tick) {
        this.artifactCacheTick = tick;
    }

    public EnumMap<ArtifactStat, Float> artifactStatCache() {
        return artifactStatCache;
    }

    public long lastPursuitTick() {
        return lastPursuitTick;
    }

    public void setLastPursuitTick(long tick) {
        this.lastPursuitTick = tick;
    }

    public long warBannerCacheTick() {
        return warBannerCacheTick;
    }

    public int warBannerStacks() {
        return warBannerStacks;
    }

    public void setWarBannerCache(long tick, int stacks) {
        this.warBannerCacheTick = tick;
        this.warBannerStacks = stacks;
    }

    public void markHudDirty() {
        this.hudDirty = true;
    }

    public boolean consumeHudDirty() {
        if (hudDirty) {
            hudDirty = false;
            return true;
        }
        return false;
    }

    public void markChainSyncDirty() {
        this.chainSyncDirty = true;
    }

    public boolean consumeChainSyncDirty() {
        if (chainSyncDirty) {
            chainSyncDirty = false;
            return true;
        }
        return false;
    }

    // ===== 克隆迁移与 NBT 持久化 =====

    public void copyFrom(PlayerCombatProfile source, boolean wasDeath) {
        if (source == null || source == this) {
            return;
        }
        // 永久成长数据与模式偏好始终完整保留
        this.primaryAffinity = source.primaryAffinity;
        this.secondaryAffinities.clear();
        this.secondaryAffinities.addAll(source.secondaryAffinities);
        this.baseMastery = source.baseMastery;
        this.baseRechargeEfficiency = source.baseRechargeEfficiency;
        this.lastElementId = source.lastElementId;
        this.chainModePreference = source.chainModePreference;

        this.masteryXp.clear();
        this.masteryXp.putAll(source.masteryXp);
        this.unlockedMasteryNodes.clear();
        for (Map.Entry<String, LinkedHashSet<String>> e : source.unlockedMasteryNodes.entrySet()) {
            this.unlockedMasteryNodes.put(e.getKey(), new LinkedHashSet<>(e.getValue()));
        }

        this.disabledReactions.clear();
        this.disabledReactions.addAll(source.disabledReactions);

        if (wasDeath) {
            this.overshield = 0.0f;
            this.lastHurtTick = NEVER_TICK;
            this.lastAttackTick = NEVER_TICK;
            this.elementEnergy = 0.0f;
            this.transLight = 0.0f;
            this.transDark = 0.0f;
            this.transActiveUntil = NEVER_TICK;
            this.eagerBuffUntil = NEVER_TICK;
            this.eagerCooldownUntil = NEVER_TICK;
            clearAllChains();
        } else {
            this.overshield = source.overshield;
            this.lastHurtTick = source.lastHurtTick;
            this.lastAttackTick = source.lastAttackTick;
            this.elementEnergy = source.elementEnergy;
            this.lastBurstTick = source.lastBurstTick;
            this.transLight = source.transLight;
            this.transDark = source.transDark;
            this.transActiveUntil = source.transActiveUntil;
            this.eagerBuffUntil = source.eagerBuffUntil;
            this.eagerCooldownUntil = source.eagerCooldownUntil;

            this.soloNotes.clear();
            this.soloNotes.addAll(source.soloNotes);
            this.soloConcerto = source.soloConcerto;
            this.lastWeaponNoteElement = source.lastWeaponNoteElement;
            this.swapWindowUntil = source.swapWindowUntil;
            this.soloCadenzaUntil = source.soloCadenzaUntil;
            this.chainCooldown = source.chainCooldown;
            this.lastChainActionTick = source.lastChainActionTick;
            this.lastChainRequestTick = source.lastChainRequestTick;
            this.lastReactionNoteTick = source.lastReactionNoteTick;
            this.lastAmbientNoteTick = source.lastAmbientNoteTick;
            this.lastRelaySupportTick = source.lastRelaySupportTick;

            this.finaleArchetype = source.finaleArchetype;
            this.finaleLeadElement = source.finaleLeadElement;
            this.finaleCodaElement = source.finaleCodaElement;
            this.finaleStage = source.finaleStage;
            this.finaleTicks = source.finaleTicks;

            this.activeCoopSessionId = null;
            clearFocusTarget();
        }
        this.hudDirty = true;
        this.chainSyncDirty = true;
    }

    public CompoundTag serializeNBT() {
        CompoundTag tag = new CompoundTag();
        tag.putFloat("Overshield", overshield);
        tag.putLong("LastHurt", lastHurtTick);
        tag.putLong("LastAttack", lastAttackTick);

        tag.putFloat("Energy", elementEnergy);
        tag.putFloat("Recharge", baseRechargeEfficiency);
        tag.putString("LastElement", lastElementId);
        tag.putLong("LastBurst", lastBurstTick);

        tag.putFloat("TransLight", transLight);
        tag.putFloat("TransDark", transDark);
        tag.putLong("TransUntil", transActiveUntil);

        if (primaryAffinity != null) {
            tag.putString("PrimaryAffinity", primaryAffinity.id());
        }
        ListTag secList = new ListTag();
        for (Element el : secondaryAffinities) {
            secList.add(StringTag.valueOf(el.id()));
        }
        tag.put("SecondaryAffinities", secList);

        tag.putInt("BaseMastery", baseMastery);
        CompoundTag xpTag = new CompoundTag();
        for (Map.Entry<String, Float> e : masteryXp.entrySet()) {
            xpTag.putFloat(e.getKey(), e.getValue());
        }
        tag.put("MasteryXp", xpTag);

        CompoundTag unlockedTag = new CompoundTag();
        for (Map.Entry<String, LinkedHashSet<String>> e : unlockedMasteryNodes.entrySet()) {
            ListTag nodeList = new ListTag();
            for (String nodeId : e.getValue()) {
                nodeList.add(StringTag.valueOf(nodeId));
            }
            unlockedTag.put(e.getKey(), nodeList);
        }
        tag.put("UnlockedNodes", unlockedTag);

        tag.putString("ChainMode", chainModePreference.id());
        tag.put("SoloNotes", writeNoteList(soloNotes));
        tag.putFloat("SoloConcerto", soloConcerto);
        if (lastWeaponNoteElement != null) {
            tag.putString("LastWeaponElement", lastWeaponNoteElement.id());
        }
        tag.putLong("SwapWindowUntil", swapWindowUntil);
        tag.putLong("SoloCadenzaUntil", soloCadenzaUntil);
        tag.putInt("ChainCooldown", chainCooldown);
        tag.putInt("FocusEntityId", focusTargetEntityId);
        if (focusTargetUuid != null) {
            tag.putUUID("FocusUuid", focusTargetUuid);
        }
        tag.putLong("LastChainAction", lastChainActionTick);
        tag.putLong("LastChainReq", lastChainRequestTick);
        tag.putLong("LastReactionNote", lastReactionNoteTick);
        tag.putLong("LastAmbientNote", lastAmbientNoteTick);
        tag.putLong("LastRelaySupport", lastRelaySupportTick);

        if (finaleArchetype != null && finaleTicks > 0) {
            tag.putString("FinaleArchetype", finaleArchetype.name());
            if (finaleLeadElement != null) {
                tag.putString("FinaleLead", finaleLeadElement.id());
            }
            if (finaleCodaElement != null) {
                tag.putString("FinaleCoda", finaleCodaElement.id());
            }
            tag.putInt("FinaleStage", finaleStage);
            tag.putInt("FinaleTicks", finaleTicks);
        }

        ListTag disabledList = new ListTag();
        for (String id : disabledReactions) {
            disabledList.add(StringTag.valueOf(id));
        }
        tag.put("DisabledReactions", disabledList);

        tag.putLong("EagerBuffUntil", eagerBuffUntil);
        tag.putLong("EagerCdUntil", eagerCooldownUntil);
        return tag;
    }

    public void deserializeNBT(CompoundTag tag) {
        this.overshield = tag.getFloat("Overshield");
        this.lastHurtTick = tag.contains("LastHurt") ? tag.getLong("LastHurt") : NEVER_TICK;
        this.lastAttackTick = tag.contains("LastAttack") ? tag.getLong("LastAttack") : NEVER_TICK;

        this.elementEnergy = Math.max(0.0f, Math.min(MAX_ENERGY, tag.getFloat("Energy")));
        this.baseRechargeEfficiency = tag.contains("Recharge") ? Math.max(0.1f, tag.getFloat("Recharge")) : 1.0f;
        this.lastElementId = tag.getString("LastElement");
        this.lastBurstTick = tag.contains("LastBurst") ? tag.getLong("LastBurst") : NEVER_TICK;

        this.transLight = Math.max(0.0f, Math.min(MAX_TRANSCENDENCE, tag.getFloat("TransLight")));
        this.transDark = Math.max(0.0f, Math.min(MAX_TRANSCENDENCE, tag.getFloat("TransDark")));
        this.transActiveUntil = tag.contains("TransUntil") ? tag.getLong("TransUntil") : NEVER_TICK;

        this.primaryAffinity = tag.contains("PrimaryAffinity")
                ? ElementRegistry.getElement(tag.getString("PrimaryAffinity")) : null;
        List<Element> loadedSec = new ArrayList<>(2);
        ListTag secList = tag.getList("SecondaryAffinities", Tag.TAG_STRING);
        for (int i = 0; i < secList.size(); i++) {
            Element el = ElementRegistry.getElement(secList.getString(i));
            if (el != null) {
                loadedSec.add(el);
            }
        }
        setSecondaryAffinities(loadedSec);

        this.baseMastery = Math.max(0, tag.getInt("BaseMastery"));
        this.masteryXp.clear();
        CompoundTag xpTag = tag.getCompound("MasteryXp");
        for (String key : xpTag.getAllKeys()) {
            float xp = xpTag.getFloat(key);
            if (xp > 0.0f) {
                this.masteryXp.put(key, xp);
            }
        }

        this.unlockedMasteryNodes.clear();
        CompoundTag unlockedTag = tag.getCompound("UnlockedNodes");
        for (String key : unlockedTag.getAllKeys()) {
            ListTag nodeList = unlockedTag.getList(key, Tag.TAG_STRING);
            LinkedHashSet<String> set = new LinkedHashSet<>();
            for (int i = 0; i < nodeList.size(); i++) {
                String id = nodeList.getString(i).trim();
                if (!id.isEmpty()) {
                    set.add(id);
                }
            }
            if (!set.isEmpty()) {
                this.unlockedMasteryNodes.put(key, set);
            }
        }

        this.chainModePreference = ChainModePreference.fromId(tag.getString("ChainMode"));
        this.soloNotes.clear();
        this.soloNotes.addAll(readNoteList(tag.getList("SoloNotes", Tag.TAG_COMPOUND)));
        this.soloConcerto = Math.max(0.0f, Math.min(MAX_CONCERTO, tag.getFloat("SoloConcerto")));
        this.lastWeaponNoteElement = tag.contains("LastWeaponElement")
                ? ElementRegistry.getElement(tag.getString("LastWeaponElement")) : null;
        this.swapWindowUntil = tag.contains("SwapWindowUntil") ? tag.getLong("SwapWindowUntil") : NEVER_TICK;
        this.soloCadenzaUntil = tag.contains("SoloCadenzaUntil") ? tag.getLong("SoloCadenzaUntil") : NEVER_TICK;
        this.chainCooldown = Math.max(0, tag.getInt("ChainCooldown"));
        this.focusTargetEntityId = tag.contains("FocusEntityId") ? tag.getInt("FocusEntityId") : NO_FOCUS_ENTITY;
        this.focusTargetUuid = tag.hasUUID("FocusUuid") ? tag.getUUID("FocusUuid") : null;
        this.lastChainActionTick = tag.contains("LastChainAction") ? tag.getLong("LastChainAction") : NEVER_TICK;
        this.lastChainRequestTick = tag.contains("LastChainReq") ? tag.getLong("LastChainReq") : NEVER_TICK;
        this.lastReactionNoteTick = tag.contains("LastReactionNote") ? tag.getLong("LastReactionNote") : NEVER_TICK;
        this.lastAmbientNoteTick = tag.contains("LastAmbientNote") ? tag.getLong("LastAmbientNote") : NEVER_TICK;
        this.lastRelaySupportTick = tag.contains("LastRelaySupport") ? tag.getLong("LastRelaySupport") : NEVER_TICK;

        this.finaleArchetype = null;
        this.finaleLeadElement = null;
        this.finaleCodaElement = null;
        this.finaleStage = 0;
        this.finaleTicks = 0;
        if (tag.contains("FinaleArchetype")) {
            try {
                ChordArchetype parsed = ChordArchetype.valueOf(tag.getString("FinaleArchetype"));
                int ticks = Math.max(0, tag.getInt("FinaleTicks"));
                if (ticks > 0) {
                    this.finaleArchetype = parsed;
                    this.finaleLeadElement = tag.contains("FinaleLead")
                            ? ElementRegistry.getElement(tag.getString("FinaleLead")) : null;
                    this.finaleCodaElement = tag.contains("FinaleCoda")
                            ? ElementRegistry.getElement(tag.getString("FinaleCoda")) : this.finaleLeadElement;
                    this.finaleStage = Math.max(1, Math.min(4, tag.getInt("FinaleStage")));
                    this.finaleTicks = ticks;
                }
            } catch (IllegalArgumentException ignored) {
            }
        }

        this.disabledReactions.clear();
        ListTag disabledList = tag.getList("DisabledReactions", Tag.TAG_STRING);
        for (int i = 0; i < disabledList.size(); i++) {
            disableReaction(disabledList.getString(i));
        }

        this.eagerBuffUntil = tag.contains("EagerBuffUntil") ? tag.getLong("EagerBuffUntil") : NEVER_TICK;
        this.eagerCooldownUntil = tag.contains("EagerCdUntil") ? tag.getLong("EagerCdUntil") : NEVER_TICK;
        this.activeCoopSessionId = null;
        this.hudDirty = true;
        this.chainSyncDirty = true;
    }

    private static ListTag writeNoteList(List<ChainNote> notes) {
        ListTag list = new ListTag();
        for (ChainNote note : notes) {
            CompoundTag nTag = new CompoundTag();
            nTag.putString("Element", note.element().id());
            nTag.putString("Source", note.source().name());
            nTag.putLong("Tick", note.createdTick());
            if (!note.contributorTag().isEmpty()) {
                nTag.putString("Tag", note.contributorTag());
            }
            list.add(nTag);
        }
        return list;
    }

    private static List<ChainNote> readNoteList(ListTag list) {
        int limit = Math.min(list.size(), MAX_SOLO_NOTES);
        List<ChainNote> result = new ArrayList<>(limit);
        for (int i = 0; i < limit; i++) {
            CompoundTag nTag = list.getCompound(i);
            Element el = ElementRegistry.getElement(nTag.getString("Element"));
            if (el == null) {
                continue;
            }
            NoteSource source = NoteSource.WEAPON;
            if (nTag.contains("Source")) {
                try {
                    source = NoteSource.valueOf(nTag.getString("Source"));
                } catch (IllegalArgumentException ignored) {
                }
            }
            long tick = nTag.getLong("Tick");
            String contributorTag = nTag.getString("Tag");
            result.add(new ChainNote(el, source, tick, null, contributorTag));
        }
        return result;
    }
}
