package org.tp.tcdex.integration.tinkers.modifier.melee;

import net.minecraft.core.particles.ParticleTypes;
import net.minecraft.network.chat.Component;
import net.minecraft.server.level.ServerLevel;
import net.minecraft.sounds.SoundEvents;
import net.minecraft.sounds.SoundSource;
import net.minecraft.world.damagesource.DamageSource;
import net.minecraft.world.entity.LivingEntity;
import net.minecraft.world.entity.player.Player;
import net.minecraft.world.level.Level;
import org.tp.tcdex.core.TcdexConstants;
import org.tp.tcdex.domain.damage.DamageHelper;
import org.tp.tcdex.integration.tinkers.modifier.base.TcdexBaseModifier;
import slimeknights.tconstruct.library.modifiers.ModifierEntry;
import slimeknights.tconstruct.library.modifiers.ModifierId;
import slimeknights.tconstruct.library.modifiers.ModifierManager;
import slimeknights.tconstruct.library.tools.nbt.IToolStackView;

/**
 * 爆裂屏障 (burst_barrier)：玩家护盾被打穿时溢出伤害 ×0.5，并向 3 格内敌人释放 4 点魔法冲击波。
 */
public class BurstBarrierModifier extends TcdexBaseModifier {

    private static final float OVERFLOW_REDUCTION = 0.5f;
    private static final float BURST_DAMAGE = 4.0f;
    private static final float BURST_RADIUS = 3.0f;

    public static void registerModifier(ModifierManager.ModifierRegistrationEvent event) {
        event.registerStatic(new ModifierId(TcdexConstants.MODID, "burst_barrier"), new BurstBarrierModifier());
    }

    @Override
    public Component getDisplayName(int level) {
        return super.getDisplayName();
    }

    @Override
    protected float modifierModifyBreakOverflow(IToolStackView tool, ModifierEntry modifier,
                                                Player player, DamageSource source, float overflow) {
        return overflow * OVERFLOW_REDUCTION;
    }

    @Override
    protected void modifierOnShieldBreak(IToolStackView tool, ModifierEntry modifier,
                                         Player player, DamageSource source, float overflow) {
        Level level = player.level();
        if (level.isClientSide) {
            return;
        }
        DamageSource burst = player.damageSources().indirectMagic(player, null);
        for (LivingEntity entity : level.getEntitiesOfClass(
                LivingEntity.class,
                player.getBoundingBox().inflate(BURST_RADIUS),
                e -> e != player && e.isAlive() && !(e instanceof Player))) {
            DamageHelper.hurtAndResetIFrames(entity, burst, BURST_DAMAGE);
        }
        level.playSound(null, player.getX(), player.getY(), player.getZ(),
                SoundEvents.GENERIC_EXPLODE, SoundSource.PLAYERS, 0.9F, 1.3F);
        if (level instanceof ServerLevel serverLevel) {
            serverLevel.sendParticles(ParticleTypes.EXPLOSION,
                    player.getX(), player.getY() + 0.5, player.getZ(),
                    10, 0.5, 0.3, 0.5, 0.02);
        }
    }
}
