package org.tp.tcdex.difficulty;

import net.minecraft.world.entity.LivingEntity;
import net.minecraft.world.entity.player.Player;
import net.minecraftforge.event.entity.living.LivingDamageEvent;
import net.minecraftforge.eventbus.api.SubscribeEvent;
import net.minecraftforge.fml.common.Mod;
import org.tp.tcdex.Tcdex;
import org.tp.tcdex.damage.ModDamageSources;
import org.tp.tcdex.element.Element;
import org.tp.tcdex.modifier.elemental.IElementalEntity;

/**
 * 元素适应：怪物受到某种元素伤害后逐渐获得对该元素的抗性（原创难度机制，鼓励换元素）。
 *
 * <p><b>只有一手伤害计入适应</b>：反应/关键词/连携引爆等派生伤害不计。
 * 否则一次连携引爆（对同一目标结算数次派生元素伤害）就能把适应值推到上限 0.5，
 * 「逐渐适应」变成「瞬间免疫」。</p>
 */
@Mod.EventBusSubscriber(modid = Tcdex.MODID, bus = Mod.EventBusSubscriber.Bus.FORGE)
public class ElementalAdaptationEvents {

    /** 每次一手元素命中提供的适应值增量 */
    private static final float ADAPTATION_PER_HIT = 0.02f;

    @SubscribeEvent
    public static void onLivingDamage(LivingDamageEvent event) {
        LivingEntity target = event.getEntity();
        if (target.level().isClientSide || target instanceof Player) {
            return;
        }
        if (ModDamageSources.isDerivedDamage(event.getSource())) {
            return; // 派生伤害（DoT/反应/连携）不推进适应
        }
        Element element = ModDamageSources.getElement(event.getSource());
        if (element == null) {
            return;
        }
        IElementalEntity.of(target).addElementAdaptation(element, ADAPTATION_PER_HIT);
    }
}
