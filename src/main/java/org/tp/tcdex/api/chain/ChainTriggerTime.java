package org.tp.tcdex.api.chain;

import java.util.Locale;

/**
 * 交响连携与特化和弦的触发时机。
 */
public enum ChainTriggerTime {
    /** 音符入槽或连携序列发生变化时 */
    NOTE_ENGRAVED,
    /** 按下 C 键主动释放和弦连携技（单人独奏释放或多人战团大合奏） */
    CHORD_RELEASE,
    /** 对失衡破绽目标释放命定终结（单人处决或多人命定合击） */
    FINISHER;

    public static ChainTriggerTime parseCompat(String raw) {
        if (raw == null || raw.isBlank()) {
            return CHORD_RELEASE;
        }
        String norm = raw.trim().toUpperCase(Locale.ROOT);
        return switch (norm) {
            case "CHAIN_CHANGE", "NOTE_ENGRAVED", "NOTE_ADDED" -> NOTE_ENGRAVED;
            case "DETONATE", "CHORD_RELEASE", "RELEASE" -> CHORD_RELEASE;
            case "FINISHER" -> FINISHER;
            default -> CHORD_RELEASE;
        };
    }
}
