package org.tp.tcdex.chain;

/**
 * 连携链时机快照（v2 风险回报模型）。
 *
 * @param phase      当前阶段（成长/成熟/衰退）
 * @param multiplier 当前时机倍率（引爆/终结伤害乘数）
 * @param ageMax     主链最老条目的年龄（tick）
 */
public record Momentum(MomentumPhase phase, float multiplier, int ageMax) {
}
