package org.tp.tcdex.integration.tinkers.modifier.elemental;

import net.minecraft.network.chat.Component;
import net.minecraft.server.level.ServerLevel;
import net.minecraft.world.entity.LivingEntity;
import net.minecraft.world.entity.projectile.Projectile;
import net.minecraft.world.phys.EntityHitResult;
import org.tp.tcdex.api.element.Elements;
import org.tp.tcdex.core.TcdexConstants;
import org.tp.tcdex.integration.tinkers.modifier.ModifierExclusivity;
import org.tp.tcdex.integration.tinkers.modifier.base.TcdexBaseModifier;
import org.tp.tcdex.integration.tinkers.modifier.hook.TcdexHooks;
import org.tp.tcdex.state.entity.ElementalEntityAccess;
import slimeknights.tconstruct.library.modifiers.ModifierEntry;
import slimeknights.tconstruct.library.modifiers.ModifierId;
import slimeknights.tconstruct.library.modifiers.ModifierManager;
import slimeknights.tconstruct.library.tools.context.ToolAttackContext;
import slimeknights.tconstruct.library.tools.nbt.IToolStackView;
import slimeknights.tconstruct.library.tools.nbt.ModDataNBT;
import slimeknights.tconstruct.library.tools.nbt.ModifierNBT;

import javax.annotation.Nullable;

/**
 * 棱镜共鸣 (prism_resonance)：攻击整体转化为棱镜伤害并施加棱镜标记（Refract 折射与永久破除棱镜盾）。
 */
public class PrismResonanceModifier extends TcdexBaseModifier {

    public static void registerModifier(ModifierManager.ModifierRegistrationEvent event) {
        event.registerStatic(new ModifierId(TcdexConstants.MODID, "prism_resonance"), new PrismResonanceModifier());
    }

    @Override
    public Component getDisplayName(int level) {
        return super.getDisplayName();
    }

    @Override
    protected Component modifierValidate(IToolStackView tool, ModifierEntry modifier) {
        return ModifierExclusivity.validate(tool, modifier);
    }

    private static void applyPrism(@Nullable IToolStackView tool, LivingEntity target) {
        if (target.level().isClientSide) {
            return;
        }
        if (target.level() instanceof ServerLevel serverLevel) {
            serverLevel.sendParticles(Elements.PRISM.particle(),
                    target.getX(), target.getY() + 1.0, target.getZ(),
                    15, 0.3, 0.3, 0.3, 0.1);
        }
        float stacks = Elements.PRISM.stacksPerHit();
        int duration = Elements.PRISM.stateDuration();
        if (tool != null) {
            for (ModifierEntry entry : tool.getModifierList()) {
                stacks = entry.getHook(TcdexHooks.ELEMENTAL_STATE_APPLY)
                        .modifyStateStacks(tool, entry, Elements.PRISM, stacks);
                duration = entry.getHook(TcdexHooks.ELEMENTAL_STATE_APPLY)
                        .modifyStateDuration(tool, entry, Elements.PRISM, duration);
            }
        }
        if (stacks > 0.0f && duration > 0) {
            ElementalEntityAccess.of(target).addElementState(Elements.PRISM, stacks, duration);
        }
    }

    @Override
    protected void modifierAfterMeleeHit(IToolStackView tool, ModifierEntry modifier,
                                         ToolAttackContext context, float damageDealt) {
        LivingEntity attacker = context.getAttacker();
        LivingEntity target = context.getLivingTarget();
        if (attacker == null || target == null) {
            return;
        }
        applyPrism(tool, target);
    }

    @Override
    protected boolean modifierOnProjectileHitEntity(ModifierNBT modifiers, ModDataNBT persistentData,
                                                    ModifierEntry modifier, Projectile projectile,
                                                    EntityHitResult hit, @Nullable LivingEntity attacker,
                                                    @Nullable LivingEntity target) {
        if (attacker == null || target == null) {
            return false;
        }
        applyPrism(null, target);
        return false;
    }
}
