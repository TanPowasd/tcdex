package org.tp.tcdex.state.client;

import net.minecraft.network.chat.Component;
import net.minecraft.resources.ResourceKey;
import net.minecraft.world.level.Level;
import org.tp.tcdex.api.chain.ChainModePreference;
import org.tp.tcdex.api.chain.ChainNote;
import org.tp.tcdex.api.chain.ChordArchetype;
import org.tp.tcdex.api.element.Element;
import org.tp.tcdex.state.entity.ElementStatus;

import javax.annotation.Nullable;
import java.util.ArrayDeque;
import java.util.ArrayList;
import java.util.Arrays;
import java.util.Collections;
import java.util.Deque;
import java.util.HashMap;
import java.util.Iterator;
import java.util.LinkedHashMap;
import java.util.List;
import java.util.Map;
import java.util.function.IntPredicate;

/**
 * 纯客户端同步数据缓存（零渲染库依赖，由 S2C 网络包在客户端主线程写入，由各 HUD 模块只读消费）。
 */
public final class ClientCombatStateCache {

    private static final int MAX_ENTITY_CACHE_SIZE = 512;
    private static final int MAX_FLOATING_TEXTS = 64;
    private static final int MAX_TITLE_QUEUE = 3;

    public record MonsterShieldInfo(String elementId, float amount) {}

    public record MonsterCombatInfo(float imbalance, int breakTicks, String breakElementId, Map<Element, Float> adaptations) {}

    public record ChainTitlePopup(Component text, int color, int kind, long bornMs) {}

    public record FloatingWorldText(ResourceKey<Level> dimension, double x, double y, double z, Component text, long bornMs) {}

    // 玩家自身状态
    private static volatile float playerShield;
    private static volatile float playerMaxShield;
    private static volatile boolean playerShieldRegenerating;
    private static volatile int eagerBuffTicks;
    private static volatile int eagerCooldownTicks;
    private static volatile byte apMode;
    private static volatile float apForbidden;
    private static volatile int apSinTicks;
    private static volatile int apCombo;
    private static volatile int devourTicks;
    private static volatile float transLight;
    private static volatile float transDark;
    private static volatile int transActiveTicks;
    private static volatile float elementEnergy;
    private static volatile float elementMaxEnergy = 100.0f;
    private static volatile float rechargeEfficiency = 1.0f;
    @Nullable
    private static volatile Element burstElement;
    private static volatile Map<Element, ElementStatus> playerElementStates = Map.of();
    private static volatile List<String> resonanceNames = List.of();

    // 连携交响状态（v3 单人独奏 / 多人合奏自适应）
    private static volatile ChainModePreference chainModePreference = ChainModePreference.AUTO;
    private static volatile boolean coopMode;
    private static volatile int coopParticipants = 1;
    private static volatile boolean canRelaySupport;
    private static volatile boolean swapWindowActive;
    private static volatile int cadenzaTicks;
    private static volatile List<ChainNote> chainNotes = List.of();
    private static volatile float concerto;
    private static volatile int chainCooldown;
    @Nullable
    private static volatile ChordArchetype finaleArchetype;
    @Nullable
    private static volatile Element finaleLeadElement;
    @Nullable
    private static volatile Element finaleCodaElement;
    private static volatile int finaleStage;
    private static volatile int finaleTicks;
    private static volatile int focusBrokenEntityId = -1;
    private static volatile long chainSyncClientTimeMs;
    private static final long[] SLOT_FLASH_START_MS = new long[4];

    // 怪物状态缓存（带容量淘汰保护）
    private static final Map<Integer, MonsterShieldInfo> MONSTER_SHIELDS = boundedMap();
    private static final Map<Integer, Map<String, Float>> MONSTER_AURAS = boundedMap();
    private static final Map<Integer, MonsterCombatInfo> MONSTER_COMBAT = boundedMap();

    // 弹字与浮动文字队列
    private static final Deque<ChainTitlePopup> TITLE_POPUPS = new ArrayDeque<>();
    private static final Deque<FloatingWorldText> FLOATING_TEXTS = new ArrayDeque<>();

    private ClientCombatStateCache() {
    }

    private static <K, V> Map<K, V> boundedMap() {
        return new LinkedHashMap<>(64, 0.75f, true) {
            @Override
            protected boolean removeEldestEntry(Map.Entry<K, V> eldest) {
                return size() > MAX_ENTITY_CACHE_SIZE;
            }
        };
    }

    public static void syncPlayerState(
            float shield, float maxShield,
            int eagerBuff, int eagerCd,
            byte allPermittedMode, float allPermittedForbidden, int allPermittedSinTicks, int allPermittedCombo,
            int devour,
            float lightEnergy, float darkEnergy, int activeTransTicks,
            float energy, float maxEnergy, float recharge,
            @Nullable Element currentBurstElement,
            Map<Element, ElementStatus> states,
            List<String> resonances
    ) {
        playerShieldRegenerating = shield > playerShield && shield < maxShield;
        playerShield = shield;
        playerMaxShield = maxShield;
        eagerBuffTicks = eagerBuff;
        eagerCooldownTicks = eagerCd;
        apMode = allPermittedMode;
        apForbidden = allPermittedForbidden;
        apSinTicks = allPermittedSinTicks;
        apCombo = allPermittedCombo;
        devourTicks = devour;
        transLight = lightEnergy;
        transDark = darkEnergy;
        transActiveTicks = activeTransTicks;
        elementEnergy = energy;
        elementMaxEnergy = maxEnergy;
        rechargeEfficiency = recharge;
        burstElement = currentBurstElement;
        playerElementStates = states == null ? Map.of() : Map.copyOf(states);
        resonanceNames = resonances == null ? List.of() : List.copyOf(resonances);
    }

    public static synchronized void syncChainState(
            ChainModePreference preference,
            boolean isCoopMode,
            int participants,
            boolean relaySupportAvailable,
            boolean swapActive,
            int cadenzaRemainingTicks,
            List<ChainNote> notes,
            float currentConcerto,
            int cooldown,
            @Nullable ChordArchetype activeFinaleArchetype,
            @Nullable Element activeFinaleLead,
            @Nullable Element activeFinaleCoda,
            int activeFinaleStage,
            int activeFinaleTicks,
            int brokenEntityId
    ) {
        long nowMs = System.currentTimeMillis();
        List<ChainNote> incoming = notes == null ? List.of() : List.copyOf(notes);
        List<ChainNote> previous = chainNotes;
        for (int i = 0; i < 4; i++) {
            if (i >= incoming.size()) {
                SLOT_FLASH_START_MS[i] = 0L;
            } else {
                ChainNote next = incoming.get(i);
                ChainNote prev = i < previous.size() ? previous.get(i) : null;
                if (prev == null
                        || !next.element().equals(prev.element())
                        || next.createdTick() != prev.createdTick()
                        || next.source() != prev.source()) {
                    SLOT_FLASH_START_MS[i] = nowMs;
                }
            }
        }

        chainModePreference = preference == null ? ChainModePreference.AUTO : preference;
        coopMode = isCoopMode;
        coopParticipants = Math.max(1, participants);
        canRelaySupport = relaySupportAvailable;
        swapWindowActive = swapActive;
        cadenzaTicks = Math.max(0, cadenzaRemainingTicks);
        chainNotes = incoming;
        concerto = Math.max(0.0f, currentConcerto);
        chainCooldown = Math.max(0, cooldown);
        finaleArchetype = activeFinaleTicks > 0 ? activeFinaleArchetype : null;
        finaleLeadElement = activeFinaleTicks > 0 ? activeFinaleLead : null;
        finaleCodaElement = activeFinaleTicks > 0 ? activeFinaleCoda : null;
        finaleStage = activeFinaleTicks > 0 ? activeFinaleStage : 0;
        finaleTicks = Math.max(0, activeFinaleTicks);
        focusBrokenEntityId = brokenEntityId;
        chainSyncClientTimeMs = nowMs;
    }

    public static synchronized long getSlotFlashStartMs(int slotIndex) {
        if (slotIndex < 0 || slotIndex >= SLOT_FLASH_START_MS.length) {
            return 0L;
        }
        return SLOT_FLASH_START_MS[slotIndex];
    }

    public static synchronized void pruneDeadEntities(IntPredicate existsInLevel) {
        MONSTER_SHIELDS.keySet().removeIf(id -> !existsInLevel.test(id));
        MONSTER_AURAS.keySet().removeIf(id -> !existsInLevel.test(id));
        MONSTER_COMBAT.keySet().removeIf(id -> !existsInLevel.test(id));
    }

    public static synchronized void syncMonsterShield(int entityId, String elementId, float amount) {
        if (elementId == null || elementId.isEmpty() || amount <= 0.0f) {
            MONSTER_SHIELDS.remove(entityId);
        } else {
            MONSTER_SHIELDS.put(entityId, new MonsterShieldInfo(elementId, amount));
        }
    }

    @Nullable
    public static synchronized MonsterShieldInfo getMonsterShield(int entityId) {
        return MONSTER_SHIELDS.get(entityId);
    }

    public static synchronized void syncMonsterAura(int entityId, String elementId, float aura) {
        if (elementId == null || elementId.isEmpty()) {
            return;
        }
        if (aura <= 0.0f) {
            Map<String, Float> auras = MONSTER_AURAS.get(entityId);
            if (auras != null) {
                auras.remove(elementId);
                if (auras.isEmpty()) {
                    MONSTER_AURAS.remove(entityId);
                }
            }
        } else {
            MONSTER_AURAS.computeIfAbsent(entityId, k -> new HashMap<>()).put(elementId, aura);
        }
    }

    public static synchronized Map<String, Float> getMonsterAuras(int entityId) {
        Map<String, Float> map = MONSTER_AURAS.get(entityId);
        return map == null ? Map.of() : Collections.unmodifiableMap(new HashMap<>(map));
    }

    public static synchronized void syncMonsterCombat(int entityId, float imbalance, int breakTicks,
                                                      String breakElementId, Map<Element, Float> adaptations) {
        if (imbalance <= 0.0f && breakTicks <= 0 && (adaptations == null || adaptations.isEmpty())) {
            MONSTER_COMBAT.remove(entityId);
        } else {
            MONSTER_COMBAT.put(entityId, new MonsterCombatInfo(
                    imbalance, breakTicks, breakElementId == null ? "" : breakElementId,
                    adaptations == null ? Map.of() : Map.copyOf(adaptations)));
        }
    }

    @Nullable
    public static synchronized MonsterCombatInfo getMonsterCombat(int entityId) {
        return MONSTER_COMBAT.get(entityId);
    }

    public static synchronized void pushChainTitle(Component text, int color, int kind) {
        if (text == null) {
            return;
        }
        TITLE_POPUPS.addLast(new ChainTitlePopup(text, color, kind, System.currentTimeMillis()));
        while (TITLE_POPUPS.size() > MAX_TITLE_QUEUE) {
            TITLE_POPUPS.pollFirst();
        }
    }

    public static synchronized List<ChainTitlePopup> snapshotActiveTitles(long nowMs, long lifetimeMs) {
        Iterator<ChainTitlePopup> it = TITLE_POPUPS.iterator();
        while (it.hasNext()) {
            if (nowMs - it.next().bornMs() > lifetimeMs) {
                it.remove();
            }
        }
        return TITLE_POPUPS.isEmpty() ? List.of() : new ArrayList<>(TITLE_POPUPS);
    }

    public static synchronized void addFloatingWorldText(ResourceKey<Level> dimension, double x, double y, double z, Component text) {
        if (dimension == null || text == null) {
            return;
        }
        FLOATING_TEXTS.addLast(new FloatingWorldText(dimension, x, y, z, text, System.currentTimeMillis()));
        while (FLOATING_TEXTS.size() > MAX_FLOATING_TEXTS) {
            FLOATING_TEXTS.pollFirst();
        }
    }

    public static synchronized List<FloatingWorldText> snapshotFloatingTexts(long nowMs, long lifetimeMs) {
        Iterator<FloatingWorldText> it = FLOATING_TEXTS.iterator();
        while (it.hasNext()) {
            if (nowMs - it.next().bornMs() > lifetimeMs) {
                it.remove();
            }
        }
        return FLOATING_TEXTS.isEmpty() ? List.of() : new ArrayList<>(FLOATING_TEXTS);
    }

    public static synchronized void clearAll() {
        playerShield = 0.0f;
        playerMaxShield = 0.0f;
        playerShieldRegenerating = false;
        eagerBuffTicks = 0;
        eagerCooldownTicks = 0;
        apMode = 0;
        apForbidden = 0.0f;
        apSinTicks = 0;
        apCombo = 0;
        devourTicks = 0;
        transLight = 0.0f;
        transDark = 0.0f;
        transActiveTicks = 0;
        elementEnergy = 0.0f;
        burstElement = null;
        playerElementStates = Map.of();
        resonanceNames = List.of();
        chainModePreference = ChainModePreference.AUTO;
        coopMode = false;
        coopParticipants = 1;
        canRelaySupport = false;
        swapWindowActive = false;
        cadenzaTicks = 0;
        chainNotes = List.of();
        concerto = 0.0f;
        chainCooldown = 0;
        finaleArchetype = null;
        finaleLeadElement = null;
        finaleCodaElement = null;
        finaleStage = 0;
        finaleTicks = 0;
        focusBrokenEntityId = -1;
        Arrays.fill(SLOT_FLASH_START_MS, 0L);
        MONSTER_SHIELDS.clear();
        MONSTER_AURAS.clear();
        MONSTER_COMBAT.clear();
        TITLE_POPUPS.clear();
        FLOATING_TEXTS.clear();
    }

    // ===== Getters =====

    public static float playerShield() { return playerShield; }
    public static float playerMaxShield() { return playerMaxShield; }
    public static boolean playerShieldRegenerating() { return playerShieldRegenerating; }
    public static int eagerBuffTicks() { return eagerBuffTicks; }
    public static int eagerCooldownTicks() { return eagerCooldownTicks; }
    public static byte apMode() { return apMode; }
    public static float apForbidden() { return apForbidden; }
    public static int apSinTicks() { return apSinTicks; }
    public static int apCombo() { return apCombo; }
    public static int devourTicks() { return devourTicks; }
    public static float transLight() { return transLight; }
    public static float transDark() { return transDark; }
    public static int transActiveTicks() { return transActiveTicks; }
    public static float elementEnergy() { return elementEnergy; }
    public static float elementMaxEnergy() { return elementMaxEnergy; }
    public static float rechargeEfficiency() { return rechargeEfficiency; }
    @Nullable public static Element burstElement() { return burstElement; }
    public static Map<Element, ElementStatus> playerElementStates() { return playerElementStates; }
    public static List<String> resonanceNames() { return resonanceNames; }

    public static ChainModePreference chainModePreference() { return chainModePreference; }
    public static boolean coopMode() { return coopMode; }
    public static int coopParticipants() { return coopParticipants; }
    public static boolean canRelaySupport() { return canRelaySupport; }
    public static boolean swapWindowActive() { return swapWindowActive; }
    public static int cadenzaTicks() { return cadenzaTicks; }
    public static List<ChainNote> chainNotes() { return chainNotes; }
    public static float concerto() { return concerto; }
    public static int chainCooldown() { return chainCooldown; }
    @Nullable public static ChordArchetype finaleArchetype() { return finaleArchetype; }
    @Nullable public static Element finaleLeadElement() { return finaleLeadElement; }
    @Nullable public static Element finaleCodaElement() { return finaleCodaElement; }
    public static int finaleStage() { return finaleStage; }
    public static int finaleTicks() { return finaleTicks; }
    public static int focusBrokenEntityId() { return focusBrokenEntityId; }
    public static long chainSyncClientTimeMs() { return chainSyncClientTimeMs; }
}
