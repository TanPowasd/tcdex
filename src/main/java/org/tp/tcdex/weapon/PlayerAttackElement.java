package org.tp.tcdex.weapon;

import net.minecraft.world.entity.player.Player;
import net.minecraft.world.item.ItemStack;
import org.tp.tcdex.api.ITinkersBridge;
import org.tp.tcdex.api.TcdexTools;
import org.tp.tcdex.element.Element;
import org.tp.tcdex.element.ElementManager;
import org.tp.tcdex.element.Elements;

import javax.annotation.Nullable;
import java.util.List;

/**
 * 玩家手持武器的攻击元素解析——<b>唯一权威实现</b>。
 *
 * <p>同一套「棱镜共鸣 &gt; 元素充能 &gt; 五项之力 &gt; 动能」优先级链此前存在三份副本：
 * {@code ElementalDamageEvents}（含五项之力随机 roll）、
 * {@code TranscendenceEvents.heldAttackElement}（无五项之力，动能返回 null）、
 * {@code ElementEnergyManager.getCurrentElement}（回退到「最后使用元素」持久数据）。
 * 三者对「动能武器」和「五项之力」的判定并不一致，导致同一次攻击在伤害系统里算烈日、
 * 在超越系统里算动能、在爆发系统里又取到上一次的元素。</p>
 *
 * <p>现在全部走本类：
 * <ul>
 *   <li>{@link #resolve} —— 完整解析（含五项之力当次随机元素与所用工具），战斗结算使用；</li>
 *   <li>{@link #current} —— 只要元素，且允许回退到「最后使用元素」，UI/爆发使用。</li>
 * </ul></p>
 */
public final class PlayerAttackElement {

    /** 棱镜共鸣词条 id：固定棱镜伤害，与元素充能互斥且优先 */
    private static final String MODIFIER_PRISM_RESONANCE = "prism_resonance";
    /** 元素充能词条 id：首次攻击固化一个随机元素 */
    private static final String MODIFIER_ELEMENTAL = "elemental";
    /** 五项之力词条 id：每次攻击随机元素 */
    private static final String MODIFIER_FIVE_FORCES = "five_forces";

    private PlayerAttackElement() {
    }

    /**
     * 一次攻击的元素解析结果。
     *
     * @param element    攻击元素；null = 动能（含「手持匠魂但无元素词条」与「非匠魂武器」）
     * @param tool       提供该元素的匠魂工具；null = 玩家未持有可用匠魂工具
     * @param fiveForces 本次元素是否由五项之力当场 roll 出（命中需额外施加对应状态）
     */
    public record Resolved(@Nullable Element element, @Nullable ItemStack tool, boolean fiveForces) {

        private static final Resolved NONE = new Resolved(null, null, false);

        public static Resolved none() {
            return NONE;
        }

        /** 是否为动能攻击（无元素） */
        public boolean isKinetic() {
            return element == null;
        }

        /** 是否持有可用匠魂工具（决定是否改写伤害类型） */
        public boolean hasTool() {
            return tool != null;
        }
    }

    /**
     * 解析玩家本次攻击的元素与来源工具（主手优先，其次副手）。
     *
     * <p>优先级：棱镜共鸣 → 元素充能（固化元素）→ 五项之力（当场随机）→ 动能。
     * 若双手都没有相关词条但持有可用匠魂工具，返回该工具 + null 元素（= 动能武器）。</p>
     */
    public static Resolved resolve(@Nullable Player player) {
        if (player == null || !TcdexTools.isAvailable()) {
            return Resolved.none();
        }
        ITinkersBridge bridge = TcdexTools.bridge();
        ItemStack fallbackTool = null;
        for (ItemStack stack : List.of(player.getMainHandItem(), player.getOffhandItem())) {
            if (!bridge.isUsableTinkersTool(stack)) {
                continue;
            }
            if (bridge.hasModifier(stack, MODIFIER_PRISM_RESONANCE)) {
                return new Resolved(Elements.PRISM, stack, false);
            }
            if (bridge.hasModifier(stack, MODIFIER_ELEMENTAL)) {
                return new Resolved(
                        bridge.getOrInitializeWeaponElement(stack, player.level().random), stack, false);
            }
            if (bridge.hasModifier(stack, MODIFIER_FIVE_FORCES)) {
                // 五项之力：用世界随机源（而非新建 RandomSource），保持可复现与低开销
                Element rolled = ElementManager.rollElement(player.level().random);
                return new Resolved(rolled, stack, rolled != null);
            }
            if (fallbackTool == null) {
                fallbackTool = stack; // 动能武器：保留工具以派发动能 hook
            }
        }
        return fallbackTool == null ? Resolved.none() : new Resolved(null, fallbackTool, false);
    }

    /**
     * 获取玩家当前的攻击元素，用于 UI / 元素爆发。
     *
     * <p>与 {@link #resolve} 的差别：无法从武器判定时，回退到「最后一次使用的元素」
     * 持久数据（玩家换成空手也能放出上一把武器的爆发）。</p>
     */
    @Nullable
    public static Element current(@Nullable Player player, @Nullable String lastElementId) {
        Resolved resolved = resolve(player);
        if (resolved.element() != null) {
            return resolved.element();
        }
        return lastElementId == null || lastElementId.isEmpty()
                ? null
                : ElementManager.parseElement(lastElementId);
    }
}
