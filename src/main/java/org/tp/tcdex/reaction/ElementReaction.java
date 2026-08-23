package org.tp.tcdex.reaction;

import org.tp.tcdex.element.Element;

import java.util.ArrayList;
import java.util.Collections;
import java.util.List;
import javax.annotation.Nullable;

/**
 * 一条 TCDEX 元素反应定义。
 *
 * <p>支持两类反应：</p>
 * <ul>
 *   <li>二元反应：aura + trigger</li>
 *   <li>三元反应：aura + trigger + catalyst（如 月 + 虚空 + 落星 → 月结晶）</li>
 * </ul>
 *
 * <p>部分反应还会在触发后给目标附加一个元素状态（如 烈日 + 冰影 → 融化并挂水）。</p>
 */
public class ElementReaction {

    private final Element auraElement;
    private final Element triggerElement;
    private final List<Element> catalystElements;
    /** 每个催化剂的消耗量；0 表示自动按 auraCost * 0.5 计算 */
    private final float catalystCost;
    /** 反应链最大连锁次数；0 = 不连锁 */
    private final int chainDepth;
    private final ReactionType type;
    private final float auraCost;
    private final int cooldownTicks;
    private final int duration;
    private final float radius;
    private final float intensity;
    private final float damage;

    /** 反应触发后附加到目标身上的元素（可为 null） */
    @Nullable
    private final Element applyElement;
    private final float applyStacks;
    private final int applyDuration;
    private final int priority;

    /** 触发所需的最小附着量（0 = 不额外限制） */
    private final float minAura;
    /** 触发时是否同时消耗本次触发元素附着 */
    private final boolean consumeTrigger;
    /** 是否要求来源必须是玩家 */
    private final boolean requirePlayerSource;
    /** 是否只注册当前方向（不自动注册反向） */
    private final boolean oneWay;

    public ElementReaction(Element auraElement, Element triggerElement, ReactionType type,
                           float auraCost, int cooldownTicks, int duration, float radius, float intensity) {
        this(auraElement, triggerElement, null, type, auraCost, cooldownTicks, duration, radius, intensity, intensity, null, 0, 0);
    }

    public ElementReaction(Element auraElement, Element triggerElement, ReactionType type,
                           float auraCost, int cooldownTicks, int duration, float radius, float intensity, float damage) {
        this(auraElement, triggerElement, null, type, auraCost, cooldownTicks, duration, radius, intensity, damage, null, 0, 0);
    }

    public ElementReaction(Element auraElement, Element triggerElement, @Nullable Element catalystElement,
                           ReactionType type, float auraCost, int cooldownTicks, int duration, float radius,
                           float intensity, float damage,
                           @Nullable Element applyElement, float applyStacks, int applyDuration) {
        this(auraElement, triggerElement, catalystElement, type, auraCost, cooldownTicks, duration, radius,
                intensity, damage, applyElement, applyStacks, applyDuration, 0);
    }

    public ElementReaction(Element auraElement, Element triggerElement, @Nullable Element catalystElement,
                           ReactionType type, float auraCost, int cooldownTicks, int duration, float radius,
                           float intensity, float damage,
                           @Nullable Element applyElement, float applyStacks, int applyDuration, int priority) {
        this(auraElement, triggerElement, catalystElement, type,
                auraCost, cooldownTicks, duration, radius, intensity, damage,
                applyElement, applyStacks, applyDuration, priority,
                0.0f, false, false);
    }

    /** 带完整触发规则的构造器 */
    public ElementReaction(Element auraElement, Element triggerElement, @Nullable Element catalystElement,
                           ReactionType type, float auraCost, int cooldownTicks, int duration, float radius,
                           float intensity, float damage,
                           @Nullable Element applyElement, float applyStacks, int applyDuration,
                           int priority, float minAura, boolean consumeTrigger, boolean requirePlayerSource) {
        this.auraElement = auraElement;
        this.triggerElement = triggerElement;
        this.catalystElements = catalystElement == null ? List.of() : List.of(catalystElement);
        this.catalystCost = 0.0f;
        this.chainDepth = 0;
        this.type = type;
        this.auraCost = Math.max(0.01f, auraCost);
        this.cooldownTicks = Math.max(0, cooldownTicks);
        this.duration = Math.max(0, duration);
        this.radius = Math.max(0.0f, radius);
        this.intensity = intensity;
        this.damage = Math.max(0.0f, damage);
        this.applyElement = applyElement;
        this.applyStacks = applyStacks;
        this.applyDuration = applyDuration;
        this.priority = priority;
        this.minAura = Math.max(0.0f, minAura);
        this.consumeTrigger = consumeTrigger;
        this.requirePlayerSource = requirePlayerSource;
        this.oneWay = false;
    }

    /** 带完整触发规则与单向标记的构造器 */
    public ElementReaction(Element auraElement, Element triggerElement, @Nullable Element catalystElement,
                           ReactionType type, float auraCost, int cooldownTicks, int duration, float radius,
                           float intensity, float damage,
                           @Nullable Element applyElement, float applyStacks, int applyDuration,
                           int priority, float minAura, boolean consumeTrigger, boolean requirePlayerSource,
                           boolean oneWay) {
        this.auraElement = auraElement;
        this.triggerElement = triggerElement;
        this.catalystElements = catalystElement == null ? List.of() : List.of(catalystElement);
        this.catalystCost = 0.0f;
        this.chainDepth = 0;
        this.type = type;
        this.auraCost = Math.max(0.01f, auraCost);
        this.cooldownTicks = Math.max(0, cooldownTicks);
        this.duration = Math.max(0, duration);
        this.radius = Math.max(0.0f, radius);
        this.intensity = intensity;
        this.damage = Math.max(0.0f, damage);
        this.applyElement = applyElement;
        this.applyStacks = applyStacks;
        this.applyDuration = applyDuration;
        this.priority = priority;
        this.minAura = Math.max(0.0f, minAura);
        this.consumeTrigger = consumeTrigger;
        this.requirePlayerSource = requirePlayerSource;
        this.oneWay = oneWay;
    }

    /** 带完整触发规则、单向标记与多催化剂的构造器 */
    public ElementReaction(Element auraElement, Element triggerElement, @Nullable List<Element> catalystElements,
                           ReactionType type, float auraCost, int cooldownTicks, int duration, float radius,
                           float intensity, float damage,
                           @Nullable Element applyElement, float applyStacks, int applyDuration,
                           int priority, float minAura, boolean consumeTrigger, boolean requirePlayerSource,
                           float catalystCost, int chainDepth, boolean oneWay) {
        this.auraElement = auraElement;
        this.triggerElement = triggerElement;
        this.catalystElements = catalystElements == null
                ? Collections.emptyList()
                : Collections.unmodifiableList(new ArrayList<>(catalystElements));
        this.type = type;
        this.auraCost = Math.max(0.01f, auraCost);
        this.cooldownTicks = Math.max(0, cooldownTicks);
        this.duration = Math.max(0, duration);
        this.radius = Math.max(0.0f, radius);
        this.intensity = intensity;
        this.damage = Math.max(0.0f, damage);
        this.applyElement = applyElement;
        this.applyStacks = applyStacks;
        this.applyDuration = applyDuration;
        this.priority = priority;
        this.minAura = Math.max(0.0f, minAura);
        this.consumeTrigger = consumeTrigger;
        this.requirePlayerSource = requirePlayerSource;
        this.catalystCost = Math.max(0.0f, catalystCost);
        this.chainDepth = Math.max(0, chainDepth);
        this.oneWay = oneWay;
    }

    public static Builder builder(Element aura, Element trigger, ReactionType type) {
        return new Builder(aura, trigger, type);
    }

    public Element getAuraElement() {
        return auraElement;
    }

    public Element getTriggerElement() {
        return triggerElement;
    }

    @Nullable
    public Element getCatalystElement() {
        return catalystElements.isEmpty() ? null : catalystElements.get(0);
    }

    /** 获取全部催化剂（可为空） */
    public List<Element> getCatalystElements() {
        return catalystElements;
    }

    /** 每个催化剂的消耗量；0 = 自动按 auraCost * 0.5 */
    public float getCatalystCost() {
        return catalystCost;
    }

    /** 反应链最大连锁次数；0 = 不连锁 */
    public int getChainDepth() {
        return chainDepth;
    }

    public ReactionType getType() {
        return type;
    }

    public float getAuraCost() {
        return auraCost;
    }

    public int getCooldownTicks() {
        return cooldownTicks;
    }

    public int getDuration() {
        return duration;
    }

    public float getRadius() {
        return radius;
    }

    public float getIntensity() {
        return intensity;
    }

    /** 伤害类反应使用的伤害值；非伤害反应通常等于 intensity */
    public float getDamage() {
        return damage;
    }

    @Nullable
    public Element getApplyElement() {
        return applyElement;
    }

    public float getApplyStacks() {
        return applyStacks;
    }

    public int getApplyDuration() {
        return applyDuration;
    }

    /** 优先级：数值越大越优先触发（默认 0） */
    public int getPriority() {
        return priority;
    }

    /** 触发所需的最小附着量（0 = 不额外限制） */
    public float getMinAura() {
        return minAura;
    }

    /** 是否消耗触发元素附着 */
    public boolean isConsumeTrigger() {
        return consumeTrigger;
    }

    /** 是否要求来源必须是玩家 */
    public boolean isRequirePlayerSource() {
        return requirePlayerSource;
    }

    /** 是否只注册当前方向 */
    public boolean isOneWay() {
        return oneWay;
    }

    public static final class Builder {
        private final Element auraElement;
        private final Element triggerElement;
        private final List<Element> catalystElements = new ArrayList<>();
        private float catalystCost = 0.0f;
        private int chainDepth = 0;
        private final ReactionType type;
        private float auraCost = 1.0f;
        private int cooldownTicks = 40;
        private int duration = 0;
        private float radius = 0.0f;
        private float intensity = 0.0f;
        private float damage = 0.0f;
        private Element applyElement;
        private float applyStacks = 0;
        private int applyDuration = 0;
        private int priority = 0;
        private float minAura = 0.0f;
        private boolean consumeTrigger = false;
        private boolean requirePlayerSource = false;
        private boolean oneWay = false;

        private Builder(Element aura, Element trigger, ReactionType type) {
            this.auraElement = aura;
            this.triggerElement = trigger;
            this.type = type;
        }

        public Builder catalyst(Element catalystElement) {
            if (catalystElement != null && !catalystElements.contains(catalystElement)) {
                catalystElements.add(catalystElement);
            }
            return this;
        }

        public Builder addCatalyst(Element catalystElement) {
            return catalyst(catalystElement);
        }

        public Builder catalystCost(float catalystCost) {
            this.catalystCost = Math.max(0.0f, catalystCost);
            return this;
        }

        public Builder chainDepth(int chainDepth) {
            this.chainDepth = Math.max(0, chainDepth);
            return this;
        }

        public Builder auraCost(float auraCost) {
            this.auraCost = auraCost;
            return this;
        }

        public Builder cooldown(int cooldownTicks) {
            this.cooldownTicks = cooldownTicks;
            return this;
        }

        public Builder duration(int duration) {
            this.duration = duration;
            return this;
        }

        public Builder radius(float radius) {
            this.radius = radius;
            return this;
        }

        public Builder intensity(float intensity) {
            this.intensity = intensity;
            return this;
        }

        public Builder damage(float damage) {
            this.damage = damage;
            return this;
        }

        public Builder applyElement(Element applyElement, float stacks, int duration) {
            this.applyElement = applyElement;
            this.applyStacks = stacks;
            this.applyDuration = duration;
            return this;
        }

        public Builder priority(int priority) {
            this.priority = priority;
            return this;
        }

        public Builder minAura(float minAura) {
            this.minAura = Math.max(0.0f, minAura);
            return this;
        }

        public Builder consumeTrigger(boolean consumeTrigger) {
            this.consumeTrigger = consumeTrigger;
            return this;
        }

        public Builder requirePlayerSource(boolean requirePlayerSource) {
            this.requirePlayerSource = requirePlayerSource;
            return this;
        }

        public Builder oneWay(boolean oneWay) {
            this.oneWay = oneWay;
            return this;
        }

        public ElementReaction build() {
            return new ElementReaction(auraElement, triggerElement, catalystElements, type,
                    auraCost, cooldownTicks, duration, radius, intensity, damage,
                    applyElement, applyStacks, applyDuration, priority,
                    minAura, consumeTrigger, requirePlayerSource, catalystCost, chainDepth, oneWay);
        }
    }
}
