package org.tp.tcdex.api;

import net.minecraft.world.entity.EquipmentSlot;
import net.minecraft.world.entity.player.Player;
import net.minecraft.world.item.ItemStack;

import javax.annotation.Nullable;
import java.util.ArrayList;
import java.util.List;
import java.util.function.BiConsumer;
import java.util.function.BiFunction;

/**
 * 匠魂桥接层统一访问点与词条派发工具。
 *
 * <p>核心系统<b>只依赖本类与 {@link ITinkersBridge} 接口</b>，实现体
 * （{@code integration.tinkers.TinkersBridge}）仅在 tconstruct 存在时被实例化并
 * 通过 {@link #set} 注入——保证未安装匠魂时不会有任何 tconstruct 类被加载。</p>
 *
 * <p><b>派发工具</b>：{@link #foldHeld}/{@link #dispatchHeld} 取代此前散落在
 * ChainManager / ElementalDamageEvents / PlayerShieldManager / ElementalMasteryManager
 * 等处的十余份「遍历主手副手 → 判定匠魂工具 → 调用 bridge 方法」样板代码。
 * 这些副本语义各不相同（首个命中 vs 全部链式、含护甲 vs 不含），
 * 现在由明确命名的方法表达意图。</p>
 */
public final class TcdexTools {

    private static volatile ITinkersBridge bridge;

    private TcdexTools() {
    }

    // ===== 桥接层注入 =====

    /** 由 Tinkers 联动 Add 包在 init 阶段注入实现 */
    public static void set(@Nullable ITinkersBridge value) {
        bridge = value;
    }

    /** 当前桥接实现；未安装匠魂时为 null */
    @Nullable
    public static ITinkersBridge bridge() {
        return bridge;
    }

    /** 匠魂联动是否可用 */
    public static boolean isAvailable() {
        return bridge != null;
    }

    // ===== 工具枚举 =====

    /**
     * 玩家手持的第一个「可用」匠魂工具（主手优先）。
     *
     * @return 工具堆栈；未安装匠魂或双手都不是可用匠魂工具时返回 null
     */
    @Nullable
    public static ItemStack firstHeldUsable(Player player) {
        ITinkersBridge b = bridge;
        if (b == null || player == null) {
            return null;
        }
        ItemStack main = player.getMainHandItem();
        if (b.isUsableTinkersTool(main)) {
            return main;
        }
        ItemStack off = player.getOffhandItem();
        return b.isUsableTinkersTool(off) ? off : null;
    }

    /** 玩家手持的全部可用匠魂工具（主手、副手） */
    public static List<ItemStack> heldUsable(Player player) {
        ITinkersBridge b = bridge;
        List<ItemStack> tools = new ArrayList<>(2);
        if (b == null || player == null) {
            return tools;
        }
        for (ItemStack stack : List.of(player.getMainHandItem(), player.getOffhandItem())) {
            if (b.isUsableTinkersTool(stack)) {
                tools.add(stack);
            }
        }
        return tools;
    }

    /** 玩家全部匠魂装备（主手 + 副手 + 四件护甲），用于全局属性汇总 */
    public static List<ItemStack> allEquipped(Player player) {
        ITinkersBridge b = bridge;
        List<ItemStack> tools = new ArrayList<>(6);
        if (b == null || player == null) {
            return tools;
        }
        for (ItemStack stack : List.of(
                player.getMainHandItem(),
                player.getOffhandItem(),
                player.getItemBySlot(EquipmentSlot.HEAD),
                player.getItemBySlot(EquipmentSlot.CHEST),
                player.getItemBySlot(EquipmentSlot.LEGS),
                player.getItemBySlot(EquipmentSlot.FEET))) {
            if (b.isTinkersTool(stack)) {
                tools.add(stack);
            }
        }
        return tools;
    }

    // ===== 词条派发 =====

    /**
     * 数值链式折叠：手持的每个可用匠魂工具依次修改数值。
     *
     * <pre>{@code
     * damage = TcdexTools.foldHeld(player, damage, (bridge, stack) -> ...);
     * }</pre>
     *
     * @param player 玩家
     * @param initial 初始值
     * @param modifier 接收 (桥接层, 工具) 并返回新值的函数（当前值通过闭包捕获不便，
     *                 故采用三参重载 {@link #foldHeld(Player, Object, TriFunction)}）
     */
    public static <T> T foldHeld(Player player, T initial, TriFunction<ITinkersBridge, ItemStack, T, T> modifier) {
        ITinkersBridge b = bridge;
        if (b == null || player == null) {
            return initial;
        }
        T value = initial;
        for (ItemStack stack : List.of(player.getMainHandItem(), player.getOffhandItem())) {
            if (b.isUsableTinkersTool(stack)) {
                value = modifier.apply(b, stack, value);
            }
        }
        return value;
    }

    /** float 特化，避免装箱 */
    public static float foldHeldFloat(Player player, float initial, FloatFold fold) {
        ITinkersBridge b = bridge;
        if (b == null || player == null) {
            return initial;
        }
        float value = initial;
        for (ItemStack stack : List.of(player.getMainHandItem(), player.getOffhandItem())) {
            if (b.isUsableTinkersTool(stack)) {
                value = fold.apply(b, stack, value);
            }
        }
        return value;
    }

    /** int 特化，避免装箱 */
    public static int foldHeldInt(Player player, int initial, IntFold fold) {
        ITinkersBridge b = bridge;
        if (b == null || player == null) {
            return initial;
        }
        int value = initial;
        for (ItemStack stack : List.of(player.getMainHandItem(), player.getOffhandItem())) {
            if (b.isUsableTinkersTool(stack)) {
                value = fold.apply(b, stack, value);
            }
        }
        return value;
    }

    /** 副作用派发：手持的每个可用匠魂工具各回调一次 */
    public static void dispatchHeld(Player player, BiConsumer<ITinkersBridge, ItemStack> action) {
        ITinkersBridge b = bridge;
        if (b == null || player == null) {
            return;
        }
        for (ItemStack stack : List.of(player.getMainHandItem(), player.getOffhandItem())) {
            if (b.isUsableTinkersTool(stack)) {
                action.accept(b, stack);
            }
        }
    }

    /**
     * 单工具数值修改：工具为 null 或匠魂不可用时原值返回。
     * 用于「已在外部确定唯一工具」的场景（如元素伤害转化）。
     */
    public static float modifyWith(@Nullable ItemStack tool, float initial,
                                   BiFunction<ITinkersBridge, ItemStack, Float> modifier) {
        ITinkersBridge b = bridge;
        if (b == null || tool == null) {
            return initial;
        }
        return modifier.apply(b, tool);
    }

    // ===== 函数式接口 =====

    /** 三参函数（泛型折叠用） */
    @FunctionalInterface
    public interface TriFunction<A, B, C, R> {
        R apply(A a, B b, C c);
    }

    /** float 折叠函数 */
    @FunctionalInterface
    public interface FloatFold {
        float apply(ITinkersBridge bridge, ItemStack tool, float value);
    }

    /** int 折叠函数 */
    @FunctionalInterface
    public interface IntFold {
        int apply(ITinkersBridge bridge, ItemStack tool, int value);
    }
}
