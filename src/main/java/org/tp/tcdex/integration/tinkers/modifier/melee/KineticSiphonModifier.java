package org.tp.tcdex.integration.tinkers.modifier.melee;

import net.minecraft.core.particles.ParticleTypes;
import net.minecraft.network.chat.Component;
import net.minecraft.server.level.ServerLevel;
import net.minecraft.sounds.SoundEvents;
import net.minecraft.sounds.SoundSource;
import net.minecraft.world.entity.LivingEntity;
import net.minecraft.world.entity.player.Player;
import net.minecraftforge.event.entity.living.LivingDeathEvent;
import org.tp.tcdex.core.TcdexConstants;
import org.tp.tcdex.domain.shield.PlayerOvershieldService;
import org.tp.tcdex.integration.tinkers.modifier.ModifierExclusivity;
import org.tp.tcdex.integration.tinkers.modifier.base.TcdexBaseModifier;
import org.tp.tcdex.integration.tinkers.modifier.hook.KineticAttackModifierHook;
import slimeknights.tconstruct.library.modifiers.ModifierEntry;
import slimeknights.tconstruct.library.modifiers.ModifierId;
import slimeknights.tconstruct.library.modifiers.ModifierManager;
import slimeknights.tconstruct.library.tools.nbt.IToolStackView;

/**
 * 动能虹吸 (kinetic_siphon)：动能武器击杀任意生物回复 2 点玩家护盾。
 */
public class KineticSiphonModifier extends TcdexBaseModifier {

    private static final float SIPHON_AMOUNT = 2.0f;

    public static void registerModifier(ModifierManager.ModifierRegistrationEvent event) {
        event.registerStatic(new ModifierId(TcdexConstants.MODID, "kinetic_siphon"), new KineticSiphonModifier());
    }

    @Override
    public Component getDisplayName(int level) {
        return super.getDisplayName();
    }

    @Override
    protected Component modifierValidate(IToolStackView tool, ModifierEntry modifier) {
        return ModifierExclusivity.validate(tool, modifier);
    }

    @Override
    protected void modifierOnKillLivingTarget(IToolStackView tool, LivingDeathEvent event,
                                              LivingEntity attacker, LivingEntity target, int level) {
        if (!KineticAttackModifierHook.isKineticTool(tool)
                || event.getSource().getEntity() != attacker
                || attacker.level().isClientSide
                || !(attacker instanceof Player player)
                || !PlayerOvershieldService.isEnabled()) {
            return;
        }

        PlayerOvershieldService.setShield(player, PlayerOvershieldService.getShield(player) + SIPHON_AMOUNT);

        player.level().playSound(null, player.getX(), player.getY(), player.getZ(),
                SoundEvents.EXPERIENCE_ORB_PICKUP, SoundSource.PLAYERS, 0.7F, 1.4F);
        if (player.level() instanceof ServerLevel serverLevel) {
            serverLevel.sendParticles(ParticleTypes.GLOW,
                    player.getX(), player.getY() + 1.2, player.getZ(),
                    10, 0.4, 0.4, 0.4, 0.02);
        }
    }
}
