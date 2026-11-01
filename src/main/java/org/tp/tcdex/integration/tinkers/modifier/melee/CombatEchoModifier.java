package org.tp.tcdex.integration.tinkers.modifier.melee;

import net.minecraft.network.chat.Component;
import net.minecraft.world.damagesource.DamageSource;
import net.minecraft.world.entity.LivingEntity;
import net.minecraft.world.entity.player.Player;
import org.tp.tcdex.core.TcdexConstants;
import org.tp.tcdex.domain.damage.DamageHelper;
import org.tp.tcdex.integration.tinkers.modifier.base.TcdexBaseModifier;
import slimeknights.tconstruct.library.modifiers.ModifierEntry;
import slimeknights.tconstruct.library.modifiers.ModifierId;
import slimeknights.tconstruct.library.modifiers.ModifierManager;
import slimeknights.tconstruct.library.tools.context.ToolAttackContext;
import slimeknights.tconstruct.library.tools.nbt.IToolStackView;

/**
 * 战斗回响 (combat_echo)：近战命中后追加一次本击实际伤害 50% 的额外攻击（无视无敌帧，正常计算护甲与归属）。
 */
public class CombatEchoModifier extends TcdexBaseModifier {

    private static final float ECHO_RATIO = 0.5F;

    public static void registerModifier(ModifierManager.ModifierRegistrationEvent event) {
        event.registerStatic(new ModifierId(TcdexConstants.MODID, "combat_echo"), new CombatEchoModifier());
    }

    @Override
    public Component getDisplayName(int level) {
        return super.getDisplayName();
    }

    @Override
    protected void modifierAfterMeleeHit(IToolStackView tool, ModifierEntry modifier,
                                         ToolAttackContext context, float damageDealt) {
        Player attacker = context.getPlayerAttacker();
        LivingEntity target = context.getLivingTarget();
        if (attacker == null || target == null || target.isDeadOrDying() || damageDealt <= 0.0F) {
            return;
        }
        if (target.level().isClientSide) {
            return;
        }
        DamageSource source = attacker.damageSources().playerAttack(attacker);
        DamageHelper.hurtAndResetIFrames(target, source, damageDealt * ECHO_RATIO);
    }
}
