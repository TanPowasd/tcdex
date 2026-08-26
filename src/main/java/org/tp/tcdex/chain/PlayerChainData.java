package org.tp.tcdex.chain;

import org.tp.tcdex.element.Element;

import javax.annotation.Nullable;
import java.util.ArrayList;
import java.util.Collections;
import java.util.List;
import java.util.UUID;

/**
 * 玩家连携数据默认实现。
 *
 * <p>单条目贡献封顶（{@link ChainManager#CONTRIBUTION_PER_ENTRY_CAP}）防止同一元素
 * 反复攻击把引爆伤害推到失控区间；行为时间戳用于脱战自动溃散；
 * 焦点目标同时保存实体 id 与 UUID 以抵御实体 id 复用。</p>
 */
public class PlayerChainData implements IPlayerChainData {

    private final List<ChainEntry> mainChain = new ArrayList<>();
    private final List<ChainEntry> focusChain = new ArrayList<>();
    private int focusTargetEntityId = NO_FOCUS;
    @Nullable
    private UUID focusTargetUuid;
    private float groupOverflow = 0.0f;
    private int detonateCooldown = 0;
    private int chainBuffTicks = 0;
    private long lastActionTime = ACTION_NEVER;
    private long nextGroupScanTime = 0L;
    private long lastActionRequestTime = ACTION_NEVER;

    @Override
    public List<ChainEntry> getMainChain() {
        return Collections.unmodifiableList(mainChain);
    }

    @Override
    public List<ChainEntry> getFocusChain() {
        return Collections.unmodifiableList(focusChain);
    }

    @Override
    public void addElement(Element element, long now, float contribution) {
        addToList(mainChain, element, now, contribution);
    }

    @Override
    public void addFocusElement(Element element, long now, float contribution) {
        addToList(focusChain, element, now, contribution);
    }

    /** 同元素合并累加（贡献封顶），新元素追加 */
    private void addToList(List<ChainEntry> list, Element element, long now, float contribution) {
        if (element == null) {
            return;
        }
        float clamped = Math.max(0.0f, contribution);
        for (int i = 0; i < list.size(); i++) {
            ChainEntry entry = list.get(i);
            if (element.equals(entry.element())) {
                float merged = Math.min(ChainManager.CONTRIBUTION_PER_ENTRY_CAP,
                        entry.contribution() + clamped);
                list.set(i, new ChainEntry(element, now, merged));
                return;
            }
        }
        list.add(new ChainEntry(element, now,
                Math.min(ChainManager.CONTRIBUTION_PER_ENTRY_CAP, clamped)));
    }

    @Override
    public void setFocusTarget(int entityId, @Nullable UUID uuid) {
        this.focusTargetEntityId = entityId;
        this.focusTargetUuid = uuid;
    }

    @Override
    public void setFocusTargetEntityId(int entityId) {
        this.focusTargetEntityId = entityId;
    }

    @Override
    public int getFocusTargetEntityId() {
        return focusTargetEntityId;
    }

    @Override
    public void setFocusTargetUuid(@Nullable UUID uuid) {
        this.focusTargetUuid = uuid;
    }

    @Override
    @Nullable
    public UUID getFocusTargetUuid() {
        return focusTargetUuid;
    }

    @Override
    public void clearMainChain() {
        mainChain.clear();
    }

    @Override
    public void clearFocusChain() {
        focusChain.clear();
        focusTargetEntityId = NO_FOCUS;
        focusTargetUuid = null;
    }

    @Override
    public void clearAll() {
        clearMainChain();
        clearFocusChain();
        groupOverflow = 0.0f;
        detonateCooldown = 0;
        chainBuffTicks = 0;
        lastActionTime = ACTION_NEVER;
        nextGroupScanTime = 0L;
        lastActionRequestTime = ACTION_NEVER;
    }

    @Override
    public void copyFrom(IPlayerChainData other) {
        if (other == null || other == this) {
            return;
        }
        mainChain.clear();
        mainChain.addAll(other.getMainChain());
        focusChain.clear();
        focusChain.addAll(other.getFocusChain());
        focusTargetEntityId = other.getFocusTargetEntityId();
        focusTargetUuid = other.getFocusTargetUuid();
        groupOverflow = other.getGroupOverflow();
        detonateCooldown = other.getDetonateCooldown();
        chainBuffTicks = other.getChainBuffTicks();
        lastActionTime = other.getLastActionTime();
        nextGroupScanTime = other.getNextGroupScanTime();
        lastActionRequestTime = other.getLastActionRequestTime();
    }

    @Override
    public int getDistinctElementCount() {
        return mainChain.size();
    }

    @Override
    public void addGroupOverflow(float amount) {
        this.groupOverflow = Math.min(ChainManager.GROUP_OVERFLOW_CAP,
                Math.max(0.0f, this.groupOverflow + amount));
    }

    @Override
    public float getGroupOverflow() {
        return groupOverflow;
    }

    @Override
    public void setGroupOverflow(float amount) {
        this.groupOverflow = Math.min(ChainManager.GROUP_OVERFLOW_CAP, Math.max(0.0f, amount));
    }

    @Override
    public int getDetonateCooldown() {
        return detonateCooldown;
    }

    @Override
    public void setDetonateCooldown(int ticks) {
        this.detonateCooldown = Math.max(0, ticks);
    }

    @Override
    public void tickCooldown() {
        if (detonateCooldown > 0) {
            detonateCooldown--;
        }
    }

    @Override
    public int getChainBuffTicks() {
        return chainBuffTicks;
    }

    @Override
    public void setChainBuffTicks(int ticks) {
        this.chainBuffTicks = Math.max(0, ticks);
    }

    @Override
    public void tickBuff() {
        if (chainBuffTicks > 0) {
            chainBuffTicks--;
        }
    }

    @Override
    public boolean isChainActive() {
        return !mainChain.isEmpty();
    }

    @Override
    public void removeExpired(long now, int lifetimeTicks) {
        // 时间回拨（跨存档导入、/time set、备份回滚）会让差值变负——负差永远
        // 不大于 lifetime，链条目变成永久不过期的「僵尸链」（审计 #28）。
        // lastUsedTime 在未来时按「刚使用」处理（不立即过期）。
        mainChain.removeIf(entry -> now - entry.lastUsedTime() > lifetimeTicks);
        focusChain.removeIf(entry -> now - entry.lastUsedTime() > lifetimeTicks);
    }

    @Override
    public void markAction(long now) {
        this.lastActionTime = now;
    }

    @Override
    public long getLastActionTime() {
        return lastActionTime;
    }

    @Override
    public long getNextGroupScanTime() {
        return nextGroupScanTime;
    }

    @Override
    public void setNextGroupScanTime(long time) {
        this.nextGroupScanTime = time;
    }

    @Override
    public long getLastActionRequestTime() {
        return lastActionRequestTime;
    }

    @Override
    public void setLastActionRequestTime(long time) {
        this.lastActionRequestTime = time;
    }
}
