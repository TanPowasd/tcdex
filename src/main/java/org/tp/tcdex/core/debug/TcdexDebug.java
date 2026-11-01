package org.tp.tcdex.core.debug;

/**
 * 运行时调试输出开关（volatile 保证指令与事件读取可见性）。
 */
public final class TcdexDebug {

    private static volatile boolean elementalEnabled = false;
    private static volatile boolean reactionDebugEnabled = false;
    private static volatile Boolean lightDebugOverride = null;

    private TcdexDebug() {
    }

    public static boolean isElementalEnabled() {
        return elementalEnabled;
    }

    public static void setElementalEnabled(boolean enabled) {
        elementalEnabled = enabled;
    }

    public static boolean isReactionDebugEnabled() {
        return reactionDebugEnabled;
    }

    public static void setReactionDebugEnabled(boolean enabled) {
        reactionDebugEnabled = enabled;
    }

    public static boolean isLightDebugEnabled(boolean configDefault) {
        Boolean override = lightDebugOverride;
        return override != null ? override : configDefault;
    }

    public static void setLightDebugOverride(boolean enabled) {
        lightDebugOverride = enabled;
    }
}
