package org.tp.tcdex.shield;

import net.minecraft.world.entity.LivingEntity;
import net.minecraft.world.entity.player.Player;
import net.minecraft.world.item.ItemStack;
import org.tp.tcdex.element.Element;

import javax.annotation.Nullable;

/**
 * 外部伤害源（法术、龙息、其他 mod 攻击）参与元素护盾结算的辅助入口。
 *
 * <p>实现已完全委托给 {@link ShieldPipeline}——本类此前是护盾结算逻辑的<b>第三份副本</b>，
 * 与玩家路径的两份在破盾爆炸比例、棱镜匹配效率、除零保护、脱战计时重置上各不相同。</p>
 */
public final class ElementalShieldHelper {

    private ElementalShieldHelper() {
    }

    /**
     * 让一次外部元素/动能伤害参与目标元素护盾结算。
     *
     * @param target        受击目标
     * @param attackElement 本次伤害元素；null 表示动能/无元素
     * @param amount        原始伤害值
     * @return 扣除护盾后仍应造成生命伤害的数值；0 = 被护盾完全吸收
     */
    public static float damageShield(LivingEntity target, @Nullable Element attackElement, float amount) {
        return damageShield(target, attackElement, amount, null, null);
    }

    /**
     * 让一次外部伤害参与护盾结算，并指定攻击者与工具（用于赋能/连携/词条 hook）。
     *
     * @param attacker 攻击者玩家（可为 null）
     * @param tool     攻击者手持匠魂工具（可为 null）
     */
    public static float damageShield(LivingEntity target, @Nullable Element attackElement, float amount,
                                     @Nullable Player attacker, @Nullable ItemStack tool) {
        ShieldPipeline.Result result = ShieldPipeline.resolve(target, attackElement, amount, attacker, tool);
        if (!result.hadShield()) {
            return amount; // 无护盾：原伤害照常结算
        }
        return result.broken() ? result.overflow() : 0.0f;
    }
}
