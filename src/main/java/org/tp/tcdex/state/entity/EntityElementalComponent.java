package org.tp.tcdex.state.entity;

import net.minecraft.nbt.CompoundTag;
import net.minecraft.nbt.ListTag;
import net.minecraft.nbt.StringTag;
import net.minecraft.nbt.Tag;
import net.minecraft.world.entity.LivingEntity;
import org.tp.tcdex.api.element.Element;

import javax.annotation.Nullable;
import java.util.ArrayList;
import java.util.Collections;
import java.util.HashMap;
import java.util.LinkedHashSet;
import java.util.List;
import java.util.Map;
import java.util.Set;
import java.util.function.BiConsumer;

/**
 * 挂载在每个 {@link LivingEntity} 上的纯状态容器（彻底剥离出 Mixin 类）。
 *
 * <p>内含六组清晰子域：
 * <ol>
 *   <li>元素状态、附着量与元素对反应冷却</li>
 *   <li>DoT 计时与冰影冻结/解冻疲劳窗口</li>
 *   <li>失衡值、破绽窗口与来源元素</li>
 *   <li>怪物元素适应</li>
 *   <li>怪物护盾（普通盾 / 元素使徒多层盾 / Boss 棱镜回复盾）与固化攻击元素</li>
 *   <li>怪物存档固化属性（生成光等、精英词缀 roll 标记与词缀列表）及网络同步脏标记</li>
 * </ol></p>
 */
public final class EntityElementalComponent {

    private static final String SAVE_ROOT_KEY = "TcdexEntity";
    private static final String KEY_SPAWN_LIGHT = "SpawnLight";
    private static final String KEY_ELITE_ROLLED = "EliteRolled";
    private static final String KEY_ELITE_AFFIXES = "EliteAffixes";

    private static volatile BiConsumer<LivingEntity, Element> clearAuraCallback = (e, el) -> {};
    private static volatile BiConsumer<LivingEntity, Element> flashCallback = (e, el) -> {};

    public static void setCallbacks(BiConsumer<LivingEntity, Element> onClearAura,
                                    BiConsumer<LivingEntity, Element> onFlash) {
        clearAuraCallback = onClearAura != null ? onClearAura : (e, el) -> {};
        flashCallback = onFlash != null ? onFlash : (e, el) -> {};
    }

    private final LivingEntity owner;

    // 1. 元素状态与附着
    private final Map<Element, ElementStatus> states = new HashMap<>();
    private final Map<Element, Long> lastElementFlash = new HashMap<>();
    private long lastDisintegrationTime = Long.MIN_VALUE;

    // 2. DoT 计数器与冻结疲劳状态
    private int scorchCounter;
    private int moonCounter;
    private int frozenTicks;
    private int freezeFatigue;
    private int thawRecovery;

    // 3. 失衡与破绽
    private float imbalance;
    private int breakTicks;
    private int imbalanceDecayCounter;
    @Nullable
    private Element breakSource;
    private boolean breakJustEntered;

    // 4. 元素适应
    private final Map<Element, Float> adaptations = new HashMap<>();

    // 5. 怪物护盾与攻击元素
    @Nullable
    private Element shieldElement;
    private float shieldAmount;
    private int shieldLayers;
    @Nullable
    private Element attackElement;
    private boolean shieldInitialized;
    private long lastShieldHitTime = Long.MIN_VALUE;
    private int shieldRegenCounter;

    // 6. 存档固化属性（光等、精英词缀）
    private int spawnLightLevel;
    private boolean eliteRolled;
    private final Set<String> eliteAffixIds = new LinkedHashSet<>();

    // 7. 脏标记（每 tick 末尾批量同步给追踪客户端）
    private boolean auraDirty;
    private boolean combatDirty;
    private boolean shieldDirty;

    public EntityElementalComponent(LivingEntity owner) {
        this.owner = owner;
    }

    public LivingEntity owner() {
        return owner;
    }

    // ===== 元素状态与附着 =====

    public float getStacks(@Nullable Element element) {
        if (element == null) {
            return 0.0f;
        }
        ElementStatus status = states.get(element);
        return status == null ? 0.0f : status.stacks();
    }

    public int getDuration(@Nullable Element element) {
        if (element == null) {
            return 0;
        }
        ElementStatus status = states.get(element);
        return status == null ? 0 : status.duration();
    }

    public float getAura(@Nullable Element element) {
        if (element == null) {
            return 0.0f;
        }
        ElementStatus status = states.get(element);
        return status == null ? 0.0f : status.aura();
    }

    @Nullable
    public ElementStatus getStatus(@Nullable Element element) {
        return element == null ? null : states.get(element);
    }

    public Map<Element, ElementStatus> statesView() {
        return Collections.unmodifiableMap(states);
    }

    public Map<Element, ElementStatus> mutableStates() {
        return states;
    }

    public void addElementState(Element element, float stacks, int duration) {
        if (element == null) {
            return;
        }
        ElementStatus status = states.computeIfAbsent(element, e -> new ElementStatus(0.0f, 0, 0.0f));
        status.addStacks(stacks);
        status.extendDuration(duration);
        status.addAura(element.auraPerHit());
        flashCallback.accept(owner, element);
        this.auraDirty = true;
    }

    public void addAuraAmount(Element element, float amount) {
        if (element == null || amount <= 0.0f) {
            return;
        }
        addAura(element, amount, element.stateDuration());
    }

    public void addAura(Element element, float amount, int duration) {
        if (element == null || amount <= 0.0f) {
            return;
        }
        ElementStatus status = states.computeIfAbsent(element, e -> new ElementStatus(0.0f, 0, 0.0f));
        status.addAura(amount);
        status.extendDuration(duration > 0 ? duration : element.stateDuration());
        flashCallback.accept(owner, element);
        this.auraDirty = true;
    }

    public float consumeAura(Element element, float amount) {
        if (element == null || amount <= 0.0f) {
            return 0.0f;
        }
        ElementStatus status = states.get(element);
        if (status == null || status.aura() <= 0.0f) {
            return 0.0f;
        }
        float consumed = status.consumeAura(amount);
        if (status.aura() <= 0.0f) {
            if (status.stacks() <= 0.0f) {
                states.remove(element);
            }
            clearAuraCallback.accept(owner, element);
        } else {
            this.auraDirty = true;
        }
        return consumed;
    }

    public void clearElementState(@Nullable Element element) {
        if (element != null && states.remove(element) != null) {
            clearAuraCallback.accept(owner, element);
        }
    }

    public void clearAllElementStates() {
        if (states.isEmpty()) {
            return;
        }
        List<Element> keys = new ArrayList<>(states.keySet());
        states.clear();
        for (Element element : keys) {
            clearAuraCallback.accept(owner, element);
        }
    }

    public long getReactionTime(@Nullable Element a, @Nullable Element b) {
        if (a == null || b == null) {
            return ElementStatus.NEVER_REACTED;
        }
        ElementStatus statusA = states.get(a);
        long timeA = statusA != null ? statusA.getReactionTime(b.id()) : ElementStatus.NEVER_REACTED;
        ElementStatus statusB = states.get(b);
        long timeB = statusB != null ? statusB.getReactionTime(a.id()) : ElementStatus.NEVER_REACTED;
        return Math.max(timeA, timeB);
    }

    public void markReaction(@Nullable Element a, @Nullable Element b, long gameTime) {
        if (a == null || b == null) {
            return;
        }
        ElementStatus statusA = states.get(a);
        if (statusA != null) {
            statusA.markReaction(b.id(), gameTime);
        }
        ElementStatus statusB = states.get(b);
        if (statusB != null) {
            statusB.markReaction(a.id(), gameTime);
        }
    }

    public long getLastFlashTime(Element element) {
        return lastElementFlash.getOrDefault(element, Long.MIN_VALUE);
    }

    public void setLastFlashTime(Element element, long gameTime) {
        lastElementFlash.put(element, gameTime);
    }

    public long lastDisintegrationTime() {
        return lastDisintegrationTime;
    }

    public void setLastDisintegrationTime(long time) {
        this.lastDisintegrationTime = time;
    }

    // ===== DoT 与冻结窗口 =====

    public int incrementScorchCounter() {
        return ++scorchCounter;
    }

    public void resetScorchCounter() {
        this.scorchCounter = 0;
    }

    public int incrementMoonCounter() {
        return ++moonCounter;
    }

    public void resetMoonCounter() {
        this.moonCounter = 0;
    }

    public int frozenTicks() {
        return frozenTicks;
    }

    public void setFrozenTicks(int frozenTicks) {
        this.frozenTicks = Math.max(0, frozenTicks);
    }

    public int freezeFatigue() {
        return freezeFatigue;
    }

    public void setFreezeFatigue(int freezeFatigue) {
        this.freezeFatigue = Math.max(0, freezeFatigue);
    }

    public int thawRecovery() {
        return thawRecovery;
    }

    public void setThawRecovery(int thawRecovery) {
        this.thawRecovery = Math.max(0, thawRecovery);
    }

    // ===== 失衡与破绽 =====

    public float imbalance() {
        return imbalance;
    }

    public int breakTicks() {
        return breakTicks;
    }

    public boolean isBroken() {
        return breakTicks > 0;
    }

    @Nullable
    public Element breakSource() {
        return breakSource;
    }

    public void addImbalance(float amount, @Nullable Element source, int breakDurationTicks) {
        if (amount <= 0.0f || breakTicks > 0) {
            return;
        }
        if (source != null) {
            this.breakSource = source;
        }
        this.imbalance = Math.min(100.0f, this.imbalance + amount);
        this.imbalanceDecayCounter = 0;
        if (this.imbalance >= 100.0f) {
            this.imbalance = 0.0f;
            this.breakTicks = Math.max(1, breakDurationTicks);
            this.breakJustEntered = true;
        }
        this.combatDirty = true;
    }

    public boolean consumeBreakJustEntered() {
        if (breakJustEntered) {
            breakJustEntered = false;
            return true;
        }
        return false;
    }

    public void setBreakTicks(int ticks) {
        this.breakTicks = Math.max(0, ticks);
        if (this.breakTicks == 0) {
            this.imbalance = 0.0f;
            this.imbalanceDecayCounter = 0;
            this.breakSource = null;
            this.breakJustEntered = false;
        }
        this.combatDirty = true;
    }

    public void resetImbalance() {
        this.imbalance = 0.0f;
        this.breakTicks = 0;
        this.imbalanceDecayCounter = 0;
        this.breakSource = null;
        this.breakJustEntered = false;
        this.combatDirty = true;
    }

    public int incrementImbalanceDecayCounter() {
        return ++imbalanceDecayCounter;
    }

    public void resetImbalanceDecayCounter() {
        this.imbalanceDecayCounter = 0;
    }

    public void decayImbalance(float amount) {
        if (imbalance > 0.0f && amount > 0.0f) {
            imbalance = Math.max(0.0f, imbalance - amount);
            combatDirty = true;
        }
    }

    // ===== 元素适应 =====

    public float getAdaptation(@Nullable Element element) {
        if (element == null) {
            return 0.0f;
        }
        return adaptations.getOrDefault(element, 0.0f);
    }

    public void addAdaptation(@Nullable Element element, float amount, float cap) {
        if (element == null || amount <= 0.0f) {
            return;
        }
        float next = Math.min(cap, getAdaptation(element) + amount);
        adaptations.put(element, next);
        combatDirty = true;
    }

    public Map<Element, Float> adaptationsView() {
        return Collections.unmodifiableMap(adaptations);
    }

    public Map<Element, Float> mutableAdaptations() {
        return adaptations;
    }

    // ===== 怪物护盾与攻击元素 =====

    public boolean isShieldInitialized() {
        return shieldInitialized;
    }

    public void markShieldInitialized() {
        this.shieldInitialized = true;
    }

    @Nullable
    public Element shieldElement() {
        return shieldElement;
    }

    public float shieldAmount() {
        return shieldAmount;
    }

    public int shieldLayers() {
        return shieldLayers;
    }

    public void setShieldLayers(int layers) {
        this.shieldLayers = Math.max(0, layers);
    }

    @Nullable
    public Element attackElement() {
        return attackElement;
    }

    public void setAttackElement(@Nullable Element attackElement) {
        this.attackElement = attackElement;
    }

    public void setShield(@Nullable Element element, float amount) {
        this.shieldElement = element;
        this.shieldAmount = element == null ? 0.0f : Math.max(0.0f, amount);
        this.attackElement = (element == null || org.tp.tcdex.api.element.Elements.KINETIC.equals(element))
                ? null : element;
        this.shieldInitialized = true;
        this.shieldDirty = true;
    }

    public void setShieldAmount(float amount) {
        this.shieldAmount = Math.max(0.0f, amount);
        this.shieldDirty = true;
    }

    /**
     * 扣减怪物当前护盾层并返回溢出量（折算效率前）。
     *
     * @param damage    折算破盾效率后的有效扣盾量
     * @param permanent 是否永久击碎（普通护盾或棱镜伤害破棱镜盾为 true；非棱镜打穿棱镜盾为 false，保留元素供回复）
     */
    public float consumeShield(float damage, boolean permanent) {
        if (shieldElement == null || shieldAmount <= 0.0f || damage <= 0.0f) {
            return Math.max(0.0f, damage);
        }
        if (damage < shieldAmount) {
            shieldAmount -= damage;
            shieldDirty = true;
            return 0.0f;
        }
        float overflow = damage - shieldAmount;
        shieldAmount = 0.0f;
        if (permanent) {
            shieldElement = null;
        }
        shieldDirty = true;
        return overflow;
    }

    public void destroyShield() {
        this.shieldElement = null;
        this.shieldAmount = 0.0f;
        this.shieldLayers = 0;
        this.shieldDirty = true;
    }

    public void markShieldHit(long gameTime) {
        this.lastShieldHitTime = gameTime;
        this.shieldRegenCounter = 0;
    }

    public long lastShieldHitTime() {
        return lastShieldHitTime;
    }

    public int incrementShieldRegenCounter() {
        return ++shieldRegenCounter;
    }

    public void resetShieldRegenCounter() {
        this.shieldRegenCounter = 0;
    }

    // ===== 存档固化属性（生成光等、精英词缀） =====

    public int spawnLightLevel() {
        return spawnLightLevel;
    }

    public void setSpawnLightLevel(int spawnLightLevel) {
        this.spawnLightLevel = Math.max(0, spawnLightLevel);
    }

    public boolean isEliteRolled() {
        return eliteRolled;
    }

    public void setEliteRolled(boolean eliteRolled) {
        this.eliteRolled = eliteRolled;
    }

    public Set<String> eliteAffixIds() {
        return Collections.unmodifiableSet(eliteAffixIds);
    }

    public void addEliteAffixId(String affixId) {
        if (affixId != null && !affixId.isBlank()) {
            eliteAffixIds.add(affixId.trim());
        }
    }

    public void save(CompoundTag entityCompound) {
        if (spawnLightLevel <= 0 && !eliteRolled && eliteAffixIds.isEmpty()) {
            return;
        }
        CompoundTag tag = new CompoundTag();
        if (spawnLightLevel > 0) {
            tag.putInt(KEY_SPAWN_LIGHT, spawnLightLevel);
        }
        if (eliteRolled) {
            tag.putBoolean(KEY_ELITE_ROLLED, true);
        }
        if (!eliteAffixIds.isEmpty()) {
            ListTag list = new ListTag();
            for (String id : eliteAffixIds) {
                list.add(StringTag.valueOf(id));
            }
            tag.put(KEY_ELITE_AFFIXES, list);
        }
        entityCompound.put(SAVE_ROOT_KEY, tag);
    }

    public void load(CompoundTag entityCompound) {
        if (!entityCompound.contains(SAVE_ROOT_KEY, Tag.TAG_COMPOUND)) {
            return;
        }
        CompoundTag tag = entityCompound.getCompound(SAVE_ROOT_KEY);
        this.spawnLightLevel = tag.getInt(KEY_SPAWN_LIGHT);
        this.eliteRolled = tag.getBoolean(KEY_ELITE_ROLLED);
        this.eliteAffixIds.clear();
        ListTag list = tag.getList(KEY_ELITE_AFFIXES, Tag.TAG_STRING);
        for (int i = 0; i < list.size(); i++) {
            addEliteAffixId(list.getString(i));
        }
    }

    // ===== 网络脏标记 =====

    public void markAuraDirty() {
        this.auraDirty = true;
    }

    public boolean consumeAuraDirty() {
        if (auraDirty) {
            auraDirty = false;
            return true;
        }
        return false;
    }

    public void markCombatDirty() {
        this.combatDirty = true;
    }

    public boolean consumeCombatDirty() {
        if (combatDirty) {
            combatDirty = false;
            return true;
        }
        return false;
    }

    public void markShieldDirty() {
        this.shieldDirty = true;
    }

    public boolean consumeShieldDirty() {
        if (shieldDirty) {
            shieldDirty = false;
            return true;
        }
        return false;
    }
}
