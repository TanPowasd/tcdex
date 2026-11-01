package org.tp.tcdex.api.chain;

import java.util.Locale;

/**
 * 玩家连携模式偏好（支持动态感知切换或个人手动锁定）。
 */
public enum ChainModePreference {
    /** 16 格内无其他活跃友方参战玩家时运行单人独奏套，检测到队友参战自动升格为多人战团合奏套 */
    AUTO("auto"),
    /** 强制始终运行单人独奏套（完全隔离战团合奏会话） */
    SOLO_ONLY("solo"),
    /** 优先尝试运行多人战团合奏套（附近有友方玩家即建立战团接力谱，独自一人时回退单人套） */
    COOP_ONLY("coop");

    private final String id;

    ChainModePreference(String id) {
        this.id = id;
    }

    public String id() {
        return id;
    }

    public static ChainModePreference fromId(String raw) {
        if (raw == null || raw.isBlank()) {
            return AUTO;
        }
        String normalized = raw.trim().toLowerCase(Locale.ROOT);
        for (ChainModePreference mode : values()) {
            if (mode.id.equals(normalized) || mode.name().toLowerCase(Locale.ROOT).equals(normalized)) {
                return mode;
            }
        }
        return AUTO;
    }
}
