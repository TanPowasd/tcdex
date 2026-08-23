package org.tp.tcdex.event;

import net.minecraft.world.entity.Entity;
import net.minecraft.world.entity.LivingEntity;
import net.minecraft.world.entity.player.Player;
import net.minecraftforge.event.entity.living.LivingDamageEvent;
import net.minecraftforge.eventbus.api.SubscribeEvent;
import net.minecraftforge.fml.common.Mod;
import org.tp.tcdex.Tcdex;
import org.tp.tcdex.damage.ModDamageSources;
import org.tp.tcdex.element.Element;
import org.tp.tcdex.modifier.elemental.IElementalEntity;
import org.tp.tcdex.element.Elements;

/**
 * 破绽/失衡战斗机制：
 * - 怪物受击时累积失衡值（记录来源元素）
 * - 失衡满进入"破绽"状态：停止行动 + 受到伤害增加 50%
 * - <b>破绽类型化</b>：最后一击的元素决定破绽性质（燃尽/脆裂/防御崩坏……见 Mixin 结算）
 */
@Mod.EventBusSubscriber(modid = Tcdex.MODID, bus = Mod.EventBusSubscriber.Bus.FORGE)
public class ImbalanceEvents {

    private static final float ELEMENT_IMBALANCE = 15.0f;
    private static final float KINETIC_IMBALANCE = 10.0f;
    /** 破绽窗口通用受击增伤 */
    private static final float BREAK_DAMAGE_MULTIPLIER = 1.5f;
    /** 冰影破绽·脆裂：窗口内受击额外增伤（碎裂加成） */
    private static final float BRITTLE_DAMAGE_MULTIPLIER = 2.0f;

    @SubscribeEvent
    public static void onLivingDamage(LivingDamageEvent event) {
        LivingEntity target = event.getEntity();
        if (target.level().isClientSide || target instanceof Player) {
            return;
        }
        IElementalEntity data = IElementalEntity.of(target);

        // 破绽期间：按破绽类型增伤，且不再累积失衡
        if (data.isBroken()) {
            float multiplier = Elements.STASIS.equals(data.getBreakSource())
                    ? BRITTLE_DAMAGE_MULTIPLIER : BREAK_DAMAGE_MULTIPLIER;
            event.setAmount(event.getAmount() * multiplier);
            // 脆裂受击反馈：冰晶迸溅
            if (multiplier > BREAK_DAMAGE_MULTIPLIER && target.level() instanceof net.minecraft.server.level.ServerLevel serverLevel) {
                serverLevel.sendParticles(net.minecraft.core.particles.ParticleTypes.SNOWFLAKE,
                        target.getX(), target.getY() + 1.0, target.getZ(), 8, 0.3, 0.3, 0.3, 0.05);
            }
            return;
        }

        Entity sourceEntity = event.getSource().getEntity();
        if (sourceEntity == null) {
            return;
        }
        Element element = ModDamageSources.getElement(event.getSource());
        // 记录来源元素以决定破绽类型；动能攻击显式传 KINETIC（防御崩坏破绽）
        if (element != null) {
            data.addImbalance(ELEMENT_IMBALANCE, element);
        } else {
            data.addImbalance(KINETIC_IMBALANCE, Elements.KINETIC);
        }
    }
}
