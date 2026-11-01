package org.tp.tcdex.api.reaction;

/**
 * TCDEX 11 类元素反应类型。
 */
public enum ReactionType {
    CONTROL,
    DAMAGE,
    AMPLIFY,
    SHIELD,
    DIFFUSION,
    CURSE,
    LEECH,
    BUFF,
    NOVA,
    PURIFY,
    VITALITY;

    /** 是否受反应伤害倍率（精通/词条/催化）缩放 */
    public boolean isDamageScaled() {
        return this == DAMAGE || this == LEECH || this == NOVA;
    }
}
