package org.tp.tcdex.api.chain;

/**
 * 四槽元素音符的入槽来源（区分普通凝聚与切手/反应/破盾/多人接力等高光音符）。
 */
public enum NoteSource {
    /** 空槽开战首次元素命中直接点亮首音 */
    OPENING(false, 12.0f),
    /** 常规协奏充能满 100 凝聚入槽 */
    CONCERTO(false, 12.0f),
    /** 武器直接凝结入槽 */
    WEAPON(false, 12.0f),
    /** 技能/法术凝结入槽 */
    SKILL(false, 15.0f),
    /** 单人套：切手窗口内切换异色武器/副手/法术触发「切手变奏」瞬时入槽 */
    SWAP(true, 25.0f),
    /** 单人套：触发元素反应时自动吸纳异色基底光环入槽 */
    REACTION(true, 15.0f),
    /** 击破怪物元素护盾直接剥离护盾元素入槽 */
    SHIELD_BREAK(true, 28.0f),
    /** 单人套：借由雨水/水域/元素痕迹/残响汲取异色音符 */
    ENVIRONMENT(false, 10.0f),
    /** 释放元素爆发或指令直接灌注高纯度音符 */
    BURST(true, 20.0f),
    /** 释放命定终结后回流凝聚的破绽回响起手音符 */
    FINISHER_ECHO(true, 10.0f),
    /** 多人套：非上一棒队友攻击触发「异人合击变奏」接力入槽 */
    COOP_RELAY(true, 35.0f),
    /** 多人套：非上一棒队友按下 C 键降下「协奏支援光束」接力入槽 */
    COOP_SUPPORT(true, 30.0f);

    private final boolean highlighted;
    private final float imbalanceBonus;

    NoteSource(boolean highlighted, float imbalanceBonus) {
        this.highlighted = highlighted;
        this.imbalanceBonus = imbalanceBonus;
    }

    public boolean highlighted() {
        return highlighted;
    }

    public float imbalanceBonus() {
        return imbalanceBonus;
    }

    public static NoteSource fromOrdinal(int ordinal) {
        NoteSource[] values = values();
        return ordinal >= 0 && ordinal < values.length ? values[ordinal] : CONCERTO;
    }
}
