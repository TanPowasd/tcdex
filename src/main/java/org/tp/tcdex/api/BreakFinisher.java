package org.tp.tcdex.api;

import net.minecraft.server.level.ServerLevel;
import net.minecraft.world.entity.LivingEntity;
import net.minecraft.world.entity.player.Player;
import org.tp.tcdex.element.Element;

import javax.annotation.Nullable;
import java.util.List;

/**
 * 破绽类型化终结技执行器（v2 原命连携）。
 *
 * <p>目标进入破绽时固化的来源元素（{@code IElementalEntity#getBreakSource()}）
 * 决定命定终结技的专属形态：烈日→燃尽、电能→过载、动能→防御崩坏……</p>
 *
 * <p>附属 Mod 可通过 {@link TcdexChainRegistry#registerBreakFinisher} 注册自定义形态，
 * 或覆盖内置元素（包括为 null 的通用形态——null 键即「无来源元素」的回落行为）。</p>
 */
@FunctionalInterface
public interface BreakFinisher {

    /**
     * 执行破绽终结技的专属效果。
     *
     * <p>调用时机：终结伤害与范围效果结算之后、破绽窗口被消耗之前。</p>
     *
     * @param level         服务端世界
     * @param player        发动者
     * @param target        破绽目标（即将消耗破绽窗口）
     * @param chainElements 本次连携链上的元素（按入链顺序）
     */
    void execute(ServerLevel level, Player player, LivingEntity target, List<Element> chainElements);

    /**
     * 获取该终结形态的显示名（弹字用）。
     * 返回 null 时使用注册表默认名。
     */
    @Nullable
    default String displayName() {
        return null;
    }
}
