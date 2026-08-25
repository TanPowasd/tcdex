package org.tp.tcdex.difficulty;

import net.minecraft.world.effect.MobEffectInstance;
import net.minecraft.world.effect.MobEffects;
import net.minecraft.world.entity.LivingEntity;
import net.minecraft.world.entity.player.Player;
import net.minecraftforge.event.entity.living.LivingEvent;
import net.minecraftforge.eventbus.api.SubscribeEvent;
import net.minecraftforge.fml.common.Mod;
import org.tp.tcdex.Tcdex;
import org.tp.tcdex.element.Element;
import org.tp.tcdex.element.ElementManager;
import org.tp.tcdex.modifier.elemental.IElementalEntity;

/**
 * 怪物协同：同元素怪物聚集时获得强化 Buff（原创难度机制）。
 *
 * <p><b>只统计已分配护盾的怪物</b>：判定读取护盾元素而非
 * {@code getAttackElement()}——后者会触发护盾懒加载，等于「扫描本身给周围
 * 每只怪物都分配一份护盾」，让协同 Buff 蔓延到本不该有护盾的生物。</p>
 */
@Mod.EventBusSubscriber(modid = Tcdex.MODID, bus = Mod.EventBusSubscriber.Bus.FORGE)
public class MonsterSynergyEvents {

    /** 判定间隔（tick） */
    private static final int INTERVAL = 40;
    /** 协同判定半径（格） */
    private static final double RADIUS = 8.0;
    /** 触发协同所需的同元素同伴数 */
    private static final int SYNERGY_COUNT = 2;
    /** Buff 时长（tick，略长于判定间隔避免闪断） */
    private static final int BUFF_DURATION = 60;

    @SubscribeEvent
    public static void onLivingTick(LivingEvent.LivingTickEvent event) {
        LivingEntity entity = event.getEntity();
        if (entity.level().isClientSide || entity instanceof Player || !ElementManager.isMonster(entity)) {
            return;
        }
        if (entity.tickCount % INTERVAL != 0) {
            return;
        }
        Element element = IElementalEntity.of(entity).getShieldElement();
        if (element == null) {
            return;
        }
        if (countNearbySameElement(entity, element) >= SYNERGY_COUNT) {
            entity.addEffect(new MobEffectInstance(MobEffects.DAMAGE_BOOST, BUFF_DURATION, 0, false, true));
            entity.addEffect(new MobEffectInstance(MobEffects.MOVEMENT_SPEED, BUFF_DURATION, 0, false, true));
            entity.addEffect(new MobEffectInstance(MobEffects.DAMAGE_RESISTANCE, BUFF_DURATION, 0, false, true));
        }
    }

    /** 统计周围同护盾元素的怪物数量 */
    private static int countNearbySameElement(LivingEntity self, Element element) {
        int count = 0;
        for (LivingEntity other : self.level().getEntitiesOfClass(LivingEntity.class,
                self.getBoundingBox().inflate(RADIUS),
                e -> e != self && e.isAlive() && !(e instanceof Player) && ElementManager.isMonster(e))) {
            if (element.equals(IElementalEntity.of(other).getShieldElement())) {
                count++;
            }
        }
        return count;
    }
}
