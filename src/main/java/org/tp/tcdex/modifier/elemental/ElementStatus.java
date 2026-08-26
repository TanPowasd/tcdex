package org.tp.tcdex.modifier.elemental;

import java.util.HashMap;
import java.util.Map;

/**
 * 实体身上的元素状态（Mixin 注入，运行时状态不存档）。
 *
 * <p>stacks 表示层数/标记强度：烈日/冰影为叠层（满 100 触发 Ignite/冻结），
 * 虚空/电弧/缚丝为标记（&gt;0 即生效）。duration 为剩余有效 tick，归零自动清除。</p>
 *
 * <p>aura 表示元素附着量，用于 TCDEX 元素反应系统（原神式附着/消耗模型）。</p>
 *
 * <p><b>反应冷却</b>按「对手元素」分别记录（{@link #reactionCooldowns}）。
 * 旧实现只有一个 {@code lastReactionTime}：同一附着元素上的所有反应共享一个时间戳，
 * 于是「烈日+冰影融化」触发后会连带把「冰影+电能聚导体」也锁住（且锁的是别人的冷却时长），
 * 每条反应各自配置的 cooldown 基本失效。</p>
 */
public class ElementStatus {

    /** 满层阈值（默认 100） */
    public static final int MAX_STACKS = 100;

    /** 层数/标记（0~100） */
    public float stacks;

    /** 剩余有效 tick */
    public int duration;

    /** 元素附着量（用于元素反应；随时间衰减，触发反应时消耗） */
    public float aura;

    /**
     * 该元素与各「对手元素 id」最近一次成功反应的世界时间。
     *
     * <p>惰性创建：大多数状态从不参与反应，避免为每个元素状态都分配一张表。</p>
     */
    private Map<String, Long> reactionCooldowns;

    public ElementStatus(float stacks, int duration) {
        this.stacks = stacks;
        this.duration = duration;
        this.aura = 0.0f;
    }

    /**
     * 获取与某对手元素的上次反应时间。
     *
     * @param otherId 对手元素 id（触发元素或附着元素，取决于调用方视角）
     * @return gameTime；从未反应过返回 {@link #NEVER_REACTED}
     */
    public long getReactionTime(String otherId) {
        if (reactionCooldowns == null || otherId == null) {
            return NEVER_REACTED;
        }
        return reactionCooldowns.getOrDefault(otherId, NEVER_REACTED);
    }

    /** 从未反应过的哨兵：Long.MIN_VALUE（不能用 0——新世界 gameTime 从 0 递增，
     *  0 会让冷却判定「now - 0 < cooldown」在新世界开局头几秒拒绝所有反应，见审计 #22） */
    public static final long NEVER_REACTED = Long.MIN_VALUE;

    /** 记录与某对手元素的反应时间 */
    public void markReaction(String otherId, long gameTime) {
        if (otherId == null) {
            return;
        }
        if (reactionCooldowns == null) {
            reactionCooldowns = new HashMap<>(2);
        }
        reactionCooldowns.put(otherId, gameTime);
    }

    /** 最近一次参与任意反应的时间（兼容旧 API / 调试展示） */
    public long getLastReactionTime() {
        if (reactionCooldowns == null || reactionCooldowns.isEmpty()) {
            return 0L;
        }
        long latest = 0L;
        for (long time : reactionCooldowns.values()) {
            latest = Math.max(latest, time);
        }
        return latest;
    }
}
