package org.tp.tcdex.state.entity;

import java.util.HashMap;
import java.util.Map;

/**
 * 实体身上的单种元素运行时状态（层数、持续时间、附着量、按对手元素的独立反应冷却）。
 */
public final class ElementStatus {

    /** 满层阈值（烈日 Ignite / 冰影 Freeze / 缚丝 Suspend 等） */
    public static final int MAX_STACKS = 100;

    /**
     * 从未反应过的哨兵时间戳（不能使用 {@code 0}，因为新世界开局 {@code gameTime == 0} 时
     * {@code now - 0 < cooldown} 会误判为冷却中）。
     */
    public static final long NEVER_REACTED = Long.MIN_VALUE;

    private float stacks;
    private int duration;
    private float aura;
    private Map<String, Long> reactionCooldowns;

    public ElementStatus(float stacks, int duration) {
        this(stacks, duration, 0.0f);
    }

    public ElementStatus(float stacks, int duration, float aura) {
        this.stacks = Math.max(0.0f, Math.min(MAX_STACKS, stacks));
        this.duration = Math.max(0, duration);
        this.aura = Math.max(0.0f, aura);
    }

    public float stacks() {
        return stacks;
    }

    public void setStacks(float stacks) {
        this.stacks = Math.max(0.0f, Math.min(MAX_STACKS, stacks));
    }

    public void addStacks(float delta) {
        if (delta > 0.0f) {
            setStacks(this.stacks + delta);
        }
    }

    public int duration() {
        return duration;
    }

    public void setDuration(int duration) {
        this.duration = Math.max(0, duration);
    }

    public void extendDuration(int minDuration) {
        this.duration = Math.max(this.duration, minDuration);
    }

    public int decrementDuration() {
        if (duration > 0) {
            duration--;
        }
        return duration;
    }

    public float aura() {
        return aura;
    }

    public void setAura(float aura) {
        this.aura = Math.max(0.0f, aura);
    }

    public void addAura(float delta) {
        if (delta > 0.0f) {
            this.aura = Math.max(0.0f, this.aura + delta);
        }
    }

    public float consumeAura(float amount) {
        if (amount <= 0.0f || aura <= 0.0f) {
            return 0.0f;
        }
        float consumed = Math.min(aura, amount);
        aura = Math.max(0.0f, aura - consumed);
        return consumed;
    }

    public long getReactionTime(String otherElementId) {
        if (reactionCooldowns == null || otherElementId == null) {
            return NEVER_REACTED;
        }
        return reactionCooldowns.getOrDefault(otherElementId, NEVER_REACTED);
    }

    public void markReaction(String otherElementId, long gameTime) {
        if (otherElementId == null || otherElementId.isEmpty()) {
            return;
        }
        if (reactionCooldowns == null) {
            reactionCooldowns = new HashMap<>(2);
        }
        reactionCooldowns.put(otherElementId, gameTime);
    }

    public long getLastReactionTime() {
        if (reactionCooldowns == null || reactionCooldowns.isEmpty()) {
            return NEVER_REACTED;
        }
        long latest = NEVER_REACTED;
        for (long t : reactionCooldowns.values()) {
            latest = Math.max(latest, t);
        }
        return latest;
    }
}
