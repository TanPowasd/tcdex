package org.tp.tcdex.chain;

/**
 * 连携链时机阶段（v2 风险回报模型）。
 *
 * <ul>
 *   <li>{@link #GROWTH} 成长期：链刚成型，引爆收益略低（×0.85），鼓励稍作等待；</li>
 *   <li>{@link #MATURITY} 成熟期：最佳引爆窗口，倍率爬升至峰值（×1.30）；</li>
 *   <li>{@link #DECLINE} 衰退期：窗口已过，倍率跌向谷底（×0.70），再不放就烂了。</li>
 * </ul>
 *
 * <p>ordinal 用于网络同步（ChainStateSyncPacket），只允许末尾追加。</p>
 */
public enum MomentumPhase {
    GROWTH,
    MATURITY,
    DECLINE
}
