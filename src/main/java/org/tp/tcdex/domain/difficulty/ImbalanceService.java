package org.tp.tcdex.domain.difficulty;

import net.minecraft.core.particles.ParticleTypes;
import net.minecraft.server.level.ServerLevel;
import net.minecraft.world.damagesource.DamageSource;
import net.minecraft.world.entity.LivingEntity;
import net.minecraft.world.entity.player.Player;
import org.tp.tcdex.api.element.Element;
import org.tp.tcdex.api.element.Elements;
import org.tp.tcdex.domain.chain.ChainFinaleBuffService;
import org.tp.tcdex.domain.damage.TcdexDamageSources;
import org.tp.tcdex.state.entity.ElementalEntityAccess;
import org.tp.tcdex.state.entity.EntityElementalComponent;

/**
 * 怪物失衡积累与破绽窗口受击增伤服务（含冰影脆裂 ×2.0 增伤与粒子反馈）。
 */
public final class ImbalanceService {

    public static final float ELEMENT_IMBALANCE = 15.0f;
    public static final float KINETIC_IMBALANCE = 10.0f;
    public static final int BREAK_DURATION_TICKS = 60;
    public static final int DECAY_INTERVAL_TICKS = 100;
    public static final float DECAY_AMOUNT = 5.0f;
    public static final float BREAK_DAMAGE_MULTIPLIER = 1.5f;
    public static final float BRITTLE_DAMAGE_MULTIPLIER = 2.0f;

    private ImbalanceService() {
    }

    /**
     * 在 {@code LivingDamageEvent} 中对非玩家目标结算破绽增伤或积累失衡值。
     */
    public static float applyAndAccumulate(LivingEntity target, DamageSource source, float amount) {
        if (target == null || target.level().isClientSide || target instanceof Player) {
            return amount;
        }
        EntityElementalComponent comp = ElementalEntityAccess.of(target);
        if (comp.isBroken()) {
            float multiplier = Elements.STASIS.equals(comp.breakSource())
                    ? BRITTLE_DAMAGE_MULTIPLIER
                    : BREAK_DAMAGE_MULTIPLIER;
            if (multiplier > BREAK_DAMAGE_MULTIPLIER && target.level() instanceof ServerLevel serverLevel) {
                serverLevel.sendParticles(ParticleTypes.SNOWFLAKE,
                        target.getX(), target.getY() + 1.0, target.getZ(), 8, 0.3, 0.3, 0.3, 0.05);
            }
            return amount * multiplier;
        }

        if (source.getEntity() == null) {
            return amount;
        }
        float imbalanceScale = source.getEntity() instanceof Player attackerPlayer
                ? ChainFinaleBuffService.getImbalanceMultiplier(attackerPlayer)
                : 1.0f;
        Element element = TcdexDamageSources.getElement(source);
        if (element != null) {
            comp.addImbalance(ELEMENT_IMBALANCE * imbalanceScale, element, BREAK_DURATION_TICKS);
        } else {
            comp.addImbalance(KINETIC_IMBALANCE * imbalanceScale, Elements.KINETIC, BREAK_DURATION_TICKS);
        }
        return amount;
    }
}
