package org.tp.tcdex.chain;

import org.tp.tcdex.element.Element;

import javax.annotation.Nullable;
import java.util.List;
import java.util.UUID;

/**
 * 玩家连携数据接口。
 *
 * <p>连携链记录玩家最近使用的元素行为，供「连携引爆 / 命定终结」结算使用。</p>
 *
 * <p><b>焦点目标</b>同时记录实体 id 与 UUID：实体 id 会被 Minecraft 复用，
 * 只凭 id 解析会在目标死亡后指向毫不相关的新实体（并对其发动终结技）。
 * UUID 作为身份校验，见 {@link ChainManager#resolveFocusTarget}。</p>
 */
public interface IPlayerChainData {

    /** 从未行动过的哨兵值 */
    long ACTION_NEVER = -1L;

    /** 无焦点目标的哨兵值 */
    int NO_FOCUS = -1;

    /** 获取玩家主链（只读视图） */
    List<ChainEntry> getMainChain();

    /** 获取当前目标准焦点链（只读视图） */
    List<ChainEntry> getFocusChain();

    /** 向主链添加一次元素行为 */
    void addElement(Element element, long now, float contribution);

    /** 向焦点链添加一次元素行为 */
    void addFocusElement(Element element, long now, float contribution);

    /**
     * 设置当前焦点目标。
     *
     * @param entityId 实体 id（{@link #NO_FOCUS} = 无）
     * @param uuid     实体 UUID，用于身份校验（可为 null）
     */
    void setFocusTarget(int entityId, @Nullable UUID uuid);

    /** 设置焦点目标实体 id（不改动 UUID；一般请用 {@link #setFocusTarget}） */
    void setFocusTargetEntityId(int entityId);

    /** 获取当前焦点目标实体 id（{@link #NO_FOCUS} = 无） */
    int getFocusTargetEntityId();

    /** 设置焦点目标 UUID（null = 不校验身份） */
    void setFocusTargetUuid(@Nullable UUID uuid);

    /** 获取焦点目标 UUID（null = 无记录） */
    @Nullable
    UUID getFocusTargetUuid();

    /** 清空主链 */
    void clearMainChain();

    /** 清空焦点链（同时清空焦点目标） */
    void clearFocusChain();

    /** 清空全部连携数据 */
    void clearAll();

    /** 从另一份连携数据拷贝全部状态（死亡/换维度重建实体时使用） */
    void copyFrom(IPlayerChainData other);

    /** 获取主链中不同元素数量 */
    int getDistinctElementCount();

    /** 增加群体连携溢出 */
    void addGroupOverflow(float amount);

    /** 获取群体连携溢出 */
    float getGroupOverflow();

    /** 设置群体连携溢出 */
    void setGroupOverflow(float amount);

    /** 获取连携引爆剩余冷却 tick */
    int getDetonateCooldown();

    /** 设置连携引爆冷却 tick */
    void setDetonateCooldown(int ticks);

    /** 每 tick 递减引爆冷却 */
    void tickCooldown();

    /** 获取连携增益剩余 tick */
    int getChainBuffTicks();

    /** 设置连携增益剩余 tick */
    void setChainBuffTicks(int ticks);

    /** 每 tick 递减连携增益 */
    void tickBuff();

    /** 主链是否仍有有效元素 */
    boolean isChainActive();

    /** 移除超过持续时间的过期连携记录 */
    void removeExpired(long now, int lifetimeTicks);

    // ===== v2：风险回报模型支持 =====

    /** 记录一次元素行为时间（用于脱战自动溃散判定） */
    void markAction(long now);

    /** 最近一次元素行为的世界时间（从未行动过返回 {@link #ACTION_NEVER}） */
    long getLastActionTime();

    /**
     * 群体连携扫描节流：下次允许扫描的世界时间。
     *
     * <p>类型为 {@code long}——世界 gameTime 是 long，旧版用 int 存放会在
     * 约 24.8 天连续运行后溢出，使节流永久失效（每次攻击都做全实体扫描）。</p>
     */
    long getNextGroupScanTime();

    /** 设置群体连携扫描节流时间点 */
    void setNextGroupScanTime(long time);

    /**
     * 上一次动作请求的世界时间（服务端节流：抵御客户端洪泛按键包）。
     *
     * @return gameTime，{@link #ACTION_NEVER} = 从未请求
     */
    long getLastActionRequestTime();

    /** 记录一次动作请求时间 */
    void setLastActionRequestTime(long time);
}
