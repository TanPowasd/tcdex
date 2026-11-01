package org.tp.tcdex.domain.element;

import net.minecraft.world.entity.player.Player;
import net.minecraft.world.item.ItemStack;
import org.tp.tcdex.api.element.Element;
import org.tp.tcdex.api.element.ElementRegistry;
import org.tp.tcdex.api.element.ElementalWeaponItem;
import org.tp.tcdex.api.element.Elements;
import org.tp.tcdex.api.spi.ToolBridge;

import javax.annotation.Nullable;
import java.util.List;

/**
 * 玩家手持武器攻击元素统一解析器（消除多处优先级漂移与无副作用查询污染）。
 *
 * <p>优先级：棱镜共鸣 ({@code prism_resonance}) &gt; 元素充能 ({@code elemental}) &gt;
 * 五项之力 ({@code five_forces}) &gt; {@link ElementalWeaponItem} &gt; 动能 ({@code null})。</p>
 */
public final class WeaponElementResolver {

    public static final String MODIFIER_PRISM_RESONANCE = "prism_resonance";
    public static final String MODIFIER_ELEMENTAL = "elemental";
    public static final String MODIFIER_FIVE_FORCES = "five_forces";

    private WeaponElementResolver() {
    }

    /**
     * 一次真实攻击的元素解析结果。
     *
     * @param element    攻击元素；{@code null} 表示动能攻击
     * @param tool       提供该攻击的可用可强化工具（决定是否走 TCDEX 伤害类型重派发与词条 Hook）
     * @param fiveForces 本次攻击元素是否由五项之力当场随机 roll 出（命中后需附加元素状态）
     */
    public record ResolvedAttack(@Nullable Element element, @Nullable ItemStack tool, boolean fiveForces) {

        private static final ResolvedAttack NONE = new ResolvedAttack(null, null, false);

        public static ResolvedAttack none() {
            return NONE;
        }

        public boolean isKinetic() {
            return element == null;
        }

        public boolean hasTool() {
            return tool != null;
        }
    }

    /**
     * 真实攻击时调用：允许首次初始化 {@code elemental} 词条元素及为 {@code five_forces} 随机 roll 本击元素。
     */
    public static ResolvedAttack resolveForAttack(@Nullable Player player) {
        if (player == null) {
            return ResolvedAttack.none();
        }
        List<ItemStack> hands = List.of(player.getMainHandItem(), player.getOffhandItem());
        ItemStack fallbackTool = null;

        if (ToolBridge.isActive()) {
            ToolBridge bridge = ToolBridge.get();
            for (ItemStack stack : hands) {
                if (!bridge.isUsableTool(stack)) {
                    continue;
                }
                if (bridge.hasModifier(stack, MODIFIER_PRISM_RESONANCE)) {
                    return new ResolvedAttack(Elements.PRISM, stack, false);
                }
                if (bridge.hasModifier(stack, MODIFIER_ELEMENTAL)) {
                    Element el = bridge.getOrInitWeaponElement(stack, player.level().random);
                    return new ResolvedAttack(el, stack, false);
                }
                if (bridge.hasModifier(stack, MODIFIER_FIVE_FORCES)) {
                    Element rolled = ElementWeightRoller.rollChargeElement(player.level().random);
                    return new ResolvedAttack(rolled, stack, rolled != null);
                }
                if (fallbackTool == null) {
                    fallbackTool = stack;
                }
            }
        }

        for (ItemStack stack : hands) {
            if (!stack.isEmpty() && stack.getItem() instanceof ElementalWeaponItem weapon) {
                Element el = weapon.getElement(stack);
                if (el != null) {
                    return new ResolvedAttack(el, fallbackTool, false);
                }
            }
        }
        return fallbackTool == null ? ResolvedAttack.none() : new ResolvedAttack(null, fallbackTool, false);
    }

    /**
     * 无副作用读取当前手持元素（供 HUD、队伍元素共鸣、元素爆发回退读取，绝不触发随机 roll 或写入工具 NBT）。
     */
    @Nullable
    public static Element peekHeldElement(@Nullable Player player, @Nullable String fallbackElementId) {
        if (player != null) {
            List<ItemStack> hands = List.of(player.getMainHandItem(), player.getOffhandItem());
            if (ToolBridge.isActive()) {
                ToolBridge bridge = ToolBridge.get();
                for (ItemStack stack : hands) {
                    if (!bridge.isUsableTool(stack)) {
                        continue;
                    }
                    if (bridge.hasModifier(stack, MODIFIER_PRISM_RESONANCE)) {
                        return Elements.PRISM;
                    }
                    if (bridge.hasModifier(stack, MODIFIER_ELEMENTAL)) {
                        Element el = bridge.getWeaponElement(stack);
                        if (el != null) {
                            return el;
                        }
                    }
                }
            }
            for (ItemStack stack : hands) {
                if (!stack.isEmpty() && stack.getItem() instanceof ElementalWeaponItem weapon) {
                    Element el = weapon.getElement(stack);
                    if (el != null) {
                        return el;
                    }
                }
            }
        }
        return (fallbackElementId == null || fallbackElementId.isEmpty())
                ? null
                : ElementRegistry.getElement(fallbackElementId);
    }
}
