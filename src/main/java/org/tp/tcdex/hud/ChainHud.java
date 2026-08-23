package org.tp.tcdex.hud;

import org.tp.tcdex.chain.ChainEntry;
import org.tp.tcdex.element.Element;

import java.util.ArrayList;
import java.util.Collections;
import java.util.HashSet;
import java.util.List;
import java.util.Map;
import java.util.Set;
import java.util.HashMap;

/**
 * 连携 HUD 客户端缓存。
 *
 * <p>由 {@link org.tp.tcdex.network.ChainStateSyncPacket} 从服务端同步，
 * 时间轴渲染见 {@link ChainTimelineHud}，弹字见 {@link ChainTitleHud}。</p>
 */
public final class ChainHud {

    private static List<ChainEntry> mainChain = Collections.emptyList();
    private static List<ChainEntry> focusChain = Collections.emptyList();
    private static float groupOverflow = 0.0f;
    private static int detonateCooldown = 0;
    private static int chainBuffTicks = 0;
    /** v2：时机阶段 ordinal（0=成长 1=成熟 2=衰退） */
    private static int momentumPhase = 0;
    /** v2：当前时机倍率 */
    private static float momentumMultiplier = 1.0f;
    /** v2：连携档位（0–3） */
    private static int tier = 0;
    /** v2：群体溢出满槽（升格就绪） */
    private static boolean overflowCharged = false;
    /** v2.1：新元素入链的闪帧起点（毫秒时间戳），供时间轴做白→本色渐变 */
    private static final Map<Element, Long> FLASH_START_MS = new HashMap<>();

    private ChainHud() {
    }

    public static void sync(List<ChainEntry> main, List<ChainEntry> focus,
                            float group, int cooldown, int buff) {
        sync(main, focus, group, cooldown, buff, 0, 1.0f, 0, false);
    }

    public static void sync(List<ChainEntry> main, List<ChainEntry> focus,
                            float group, int cooldown, int buff,
                            int momentumPhase, float momentumMultiplier, int tier, boolean overflowCharged) {
        // v2.1：闪帧差分——本次新出现的元素记为"刚入链"
        long nowMs = System.currentTimeMillis();
        Set<Element> present = new HashSet<>();
        for (ChainEntry entry : main) {
            if (entry.element() != null) {
                present.add(entry.element());
            }
        }
        FLASH_START_MS.keySet().retainAll(present);
        for (Element element : present) {
            FLASH_START_MS.putIfAbsent(element, nowMs);
        }

        mainChain = List.copyOf(main);
        focusChain = List.copyOf(focus);
        groupOverflow = group;
        detonateCooldown = cooldown;
        chainBuffTicks = buff;
        ChainHud.momentumPhase = momentumPhase;
        ChainHud.momentumMultiplier = momentumMultiplier;
        ChainHud.tier = tier;
        ChainHud.overflowCharged = overflowCharged;
    }

    public static List<ChainEntry> getMainChain() {
        return new ArrayList<>(mainChain);
    }

    public static List<ChainEntry> getFocusChain() {
        return new ArrayList<>(focusChain);
    }

    public static float getGroupOverflow() {
        return groupOverflow;
    }

    public static int getDetonateCooldown() {
        return detonateCooldown;
    }

    public static int getChainBuffTicks() {
        return chainBuffTicks;
    }

    /** v2：时机阶段 ordinal（0=成长 1=成熟 2=衰退） */
    public static int getMomentumPhase() {
        return momentumPhase;
    }

    /** v2：当前时机倍率 */
    public static float getMomentumMultiplier() {
        return momentumMultiplier;
    }

    /** v2：连携档位（0–3） */
    public static int getTier() {
        return tier;
    }

    /** v2：群体溢出是否满槽（升格就绪） */
    public static boolean isOverflowCharged() {
        return overflowCharged;
    }

    /**
     * v2.1：元素入链闪帧起点（毫秒）。
     *
     * @return 时间戳；0 表示该元素不是新入链（不闪）
     */
    public static long getFlashStartMs(Element element) {
        return FLASH_START_MS.getOrDefault(element, 0L);
    }
}
