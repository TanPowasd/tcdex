package org.tp.tcdex.api.chain;

import org.tp.tcdex.api.reaction.ReactionType;

/**
 * 数据驱动特化和弦（Signature Chord）的附加效果配置。
 */
public record SignatureChordEffect(
        ReactionType type,
        float damage,
        float radius,
        int duration,
        float intensity,
        boolean selfBuff,
        boolean triggerReactions
) {
    public SignatureChordEffect {
        type = type == null ? ReactionType.DAMAGE : type;
    }

    public int durationTicks() {
        return duration;
    }
}
