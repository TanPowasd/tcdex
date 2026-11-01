package org.tp.tcdex.api.chain;

/**
 * 元素交响连携支持的元素行为类型与基础协奏充能值（满 100 凝聚 1 枚音符）。
 */
public enum ElementActionType {
    /** 常规武器近战/远程攻击 */
    MELEE(35.0f),
    /** 法术、龙息或词条技能 */
    SKILL(55.0f),
    /** 元素爆发主动技能（直接凝聚高光音符） */
    BURST(100.0f),
    /** 元素反应完成 */
    REACTION(50.0f),
    /** 地面元素残响引爆 */
    ECHO(45.0f),
    /** 击破怪物元素护盾（直接剥离凝聚高光音符） */
    SHIELD_BREAK(100.0f);

    private final float concertoGain;

    ElementActionType(float concertoGain) {
        this.concertoGain = concertoGain;
    }

    public float concertoGain() {
        return concertoGain;
    }
}
