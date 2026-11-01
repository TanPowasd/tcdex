package org.tp.tcdex.domain.difficulty;

import net.minecraft.world.effect.MobEffectInstance;
import net.minecraft.world.effect.MobEffects;
import net.minecraft.world.entity.LivingEntity;
import net.minecraft.world.entity.player.Player;
import org.tp.tcdex.api.element.Element;
import org.tp.tcdex.domain.element.ElementResistanceService;
import org.tp.tcdex.state.entity.ElementalEntityAccess;
import org.tp.tcdex.state.entity.EntityElementalComponent;

/**
 * 怪物同元素协同服务：8 格内存在至少 2 名同护盾元素同伴时，每 40 tick 刷新力量/速度/抗性 I。
 */
public final class MonsterSynergyService {

    public static final int INTERVAL = 40;
    public static final double RADIUS = 8.0;
    public static final int SYNERGY_COUNT = 2;
    public static final int BUFF_DURATION = 60;

    private MonsterSynergyService() {
    }

    public static void tickEntity(LivingEntity entity, EntityElementalComponent comp) {
        if (entity instanceof Player || entity.tickCount % INTERVAL != 0) {
            return;
        }
        Element shieldElement = comp.shieldElement();
        if (shieldElement == null || !ElementResistanceService.isMonster(entity)) {
            return;
        }
        if (countNearbySameShield(entity, shieldElement) >= SYNERGY_COUNT) {
            entity.addEffect(new MobEffectInstance(MobEffects.DAMAGE_BOOST, BUFF_DURATION, 0, false, true));
            entity.addEffect(new MobEffectInstance(MobEffects.MOVEMENT_SPEED, BUFF_DURATION, 0, false, true));
            entity.addEffect(new MobEffectInstance(MobEffects.DAMAGE_RESISTANCE, BUFF_DURATION, 0, false, true));
        }
    }

    private static int countNearbySameShield(LivingEntity self, Element shieldElement) {
        int count = 0;
        for (LivingEntity other : self.level().getEntitiesOfClass(LivingEntity.class,
                self.getBoundingBox().inflate(RADIUS),
                e -> e != self && e.isAlive() && !(e instanceof Player) && ElementResistanceService.isMonster(e))) {
            if (shieldElement.equals(ElementalEntityAccess.of(other).shieldElement())) {
                count++;
                if (count >= SYNERGY_COUNT) {
                    return count;
                }
            }
        }
        return count;
    }
}
