package org.tp.tcdex.api.chain;

import javax.annotation.Nullable;
import java.util.Locale;

/**
 * 五大和弦范式（正交划分任意 2~4 槽音符组合，衍生截然不同的主动连携技、持续领域与连携余韵增益）。
 */
public enum ChordArchetype {
    /** 同素叠唱 · 纯粹咏叹（D = 1，单色纯化贯通与高额削韧） */
    MONOCHROME_ARIA("monochrome_aria", 0xFFFFE08A,
            "chord.tcdex.monochrome_aria", "finale.tcdex.monochrome_aria"),
    /** 双色交响 · 协奏回旋（D = 2 非光暗对撞，铺底强制反应与收尾元素追击） */
    DUAL_DUET("dual_duet", 0xFF6CE6FF,
            "chord.tcdex.dual_duet", "finale.tcdex.dual_duet"),
    /** 光暗混成 · 暮光蚀刻（D = 2 且同含光与暗或含棱镜，引力坍缩聚怪、全护盾克制与超越充能） */
    TWILIGHT_ECLIPSE("twilight_eclipse", 0xFFC77DFF,
            "chord.tcdex.twilight_eclipse", "finale.tcdex.twilight_eclipse"),
    /** 三彩协奏 · 元素风暴（D = 3，大范围三色螺旋风暴与崩解催化） */
    TRIAD_SYMPHONY("triad_symphony", 0xFFFFB347,
            "chord.tcdex.triad_symphony", "finale.tcdex.triad_symphony"),
    /** 万象终章 · 原命崩解（D = 4 四槽全异色，全场四相轰炸与原命裂隙） */
    OMNI_FINALE("omni_finale", 0xFFFF66CC,
            "chord.tcdex.omni_finale", "finale.tcdex.omni_finale");

    private final String id;
    private final int accentColor;
    private final String chordTranslationKey;
    private final String finaleTranslationKey;

    ChordArchetype(String id, int accentColor, String chordTranslationKey, String finaleTranslationKey) {
        this.id = id;
        this.accentColor = accentColor;
        this.chordTranslationKey = chordTranslationKey;
        this.finaleTranslationKey = finaleTranslationKey;
    }

    public String id() {
        return id;
    }

    public int accentColor() {
        return accentColor;
    }

    public String chordTranslationKey() {
        return chordTranslationKey;
    }

    public String translationKey() {
        return chordTranslationKey;
    }

    public String finaleTranslationKey() {
        return finaleTranslationKey;
    }

    @Nullable
    public static ChordArchetype fromId(@Nullable String raw) {
        if (raw == null || raw.isBlank()) {
            return null;
        }
        String norm = raw.trim().toLowerCase(Locale.ROOT);
        for (ChordArchetype archetype : values()) {
            if (archetype.id.equals(norm) || archetype.name().toLowerCase(Locale.ROOT).equals(norm)) {
                return archetype;
            }
        }
        return null;
    }

    @Nullable
    public static ChordArchetype fromOrdinal(int ordinal) {
        ChordArchetype[] values = values();
        return ordinal >= 0 && ordinal < values.length ? values[ordinal] : null;
    }
}
