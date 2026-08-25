package org.tp.tcdex.element;

/**
 * 怪物元素攻击管理。
 *
 * <p>两个标量都 volatile：{@link #reloadAttackConfig} 可能由 Forge 配置文件监视线程调用
 * （见 {@code Config.onLoad} 的线程说明），判定在游戏线程。</p>
 */
public final class ElementMonsterAttackManager {

    private static volatile boolean attackEnabled = true;
    private static volatile float attackChance = 1.0f;

    private ElementMonsterAttackManager() {
    }

    public static boolean isAttackEnabled() {
        return attackEnabled;
    }

    public static float getAttackChance() {
        return attackChance;
    }

    public static void setAttackChance(float chance) {
        attackChance = Math.max(0.0f, Math.min(1.0f, chance));
    }

    public static void reloadAttackConfig(boolean enabled, double chance) {
        attackEnabled = enabled;
        attackChance = (float) Math.max(0.0, Math.min(1.0, chance));
    }
}
