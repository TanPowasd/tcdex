package org.tp.tcdex.integration.tinkers.modifier.melee;

import net.minecraft.core.particles.ParticleTypes;
import net.minecraft.network.chat.Component;
import net.minecraft.resources.ResourceLocation;
import net.minecraft.server.level.ServerLevel;
import net.minecraft.sounds.SoundEvents;
import net.minecraft.sounds.SoundSource;
import net.minecraft.world.damagesource.DamageSource;
import net.minecraft.world.entity.LivingEntity;
import net.minecraft.world.entity.player.Player;
import net.minecraft.world.item.ItemStack;
import net.minecraft.world.level.Level;
import org.tp.tcdex.core.TcdexConstants;
import org.tp.tcdex.domain.damage.DamageHelper;
import org.tp.tcdex.domain.damage.TcdexDamageSources;
import org.tp.tcdex.integration.tinkers.modifier.ModifierExclusivity;
import org.tp.tcdex.integration.tinkers.modifier.base.TcdexBaseModifier;
import org.tp.tcdex.integration.tinkers.modifier.hook.KineticAttackModifierHook;
import slimeknights.tconstruct.library.modifiers.ModifierEntry;
import slimeknights.tconstruct.library.modifiers.ModifierId;
import slimeknights.tconstruct.library.modifiers.ModifierManager;
import slimeknights.tconstruct.library.tools.context.ToolAttackContext;
import slimeknights.tconstruct.library.tools.nbt.IToolStackView;
import slimeknights.tconstruct.library.tools.nbt.ModDataNBT;
import slimeknights.tconstruct.library.tools.nbt.ToolStack;
import slimeknights.tconstruct.tools.stats.ToolType;

/**
 * 动能震颤 (kinetic_tremors)：动能近战武器连续命中同一目标 5 次触发 3 格 5 点动能地震波并击退周围敌人。
 */
public class KineticTremorsModifier extends TcdexBaseModifier {

    public static final ToolType[] CAN_BE_USE_ON_TYPES = {ToolType.MELEE};

    private static final ResourceLocation TARGET_KEY = TcdexConstants.id("tremor_target");
    private static final ResourceLocation STACKS_KEY = TcdexConstants.id("tremor_stacks");
    private static final ResourceLocation DECAY_KEY = TcdexConstants.id("tremor_decay");

    private static final int MAX_STACKS = 5;
    private static final int DECAY_TICKS = 80;
    private static final float BURST_DAMAGE = 5.0f;
    private static final float BURST_RADIUS = 3.0f;
    private static final double KNOCKBACK = 0.8;

    public static void registerModifier(ModifierManager.ModifierRegistrationEvent event) {
        event.registerStatic(new ModifierId(TcdexConstants.MODID, "kinetic_tremors"), new KineticTremorsModifier());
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
    protected void modifierAfterMeleeHit(IToolStackView tool, ModifierEntry modifier,
                                         ToolAttackContext context, float damageDealt) {
        if (!canModified(tool) || !KineticAttackModifierHook.isKineticTool(tool)) {
            return;
        }
        LivingEntity attacker = context.getAttacker();
        LivingEntity target = context.getLivingTarget();
        if (attacker == null || target == null || attacker.level().isClientSide) {
            return;
        }
        if (target.isDeadOrDying() || damageDealt <= 0.0F) {
            return;
        }

        ModDataNBT data = tool.getPersistentData();
        String targetId = target.getStringUUID();
        int stacks = data.getInt(STACKS_KEY);
        if (!targetId.equals(data.getString(TARGET_KEY))) {
            stacks = 0;
            data.putString(TARGET_KEY, targetId);
        }
        stacks++;
        data.putInt(STACKS_KEY, stacks);
        data.putInt(DECAY_KEY, 0);

        if (stacks >= MAX_STACKS) {
            data.remove(TARGET_KEY);
            data.remove(STACKS_KEY);
            triggerTremor(target, attacker);
        }

        if (tool instanceof ToolStack toolStack) {
            ItemStack main = attacker.getMainHandItem();
            if (!main.isEmpty() && main.getItem() == tool.getItem()) {
                toolStack.updateStack(main);
            } else {
                ItemStack off = attacker.getOffhandItem();
                if (!off.isEmpty() && off.getItem() == tool.getItem()) {
                    toolStack.updateStack(off);
                }
            }
        }
    }

    @Override
    protected void modifierOnInventoryTick(IToolStackView tool, ModifierEntry modifier, Level world,
                                           LivingEntity holder, int itemSlot, boolean isSelected,
                                           boolean isCorrectSlot, ItemStack stack) {
        if (world.isClientSide || !canModified(tool) || !KineticAttackModifierHook.isKineticTool(tool)) {
            return;
        }
        ModDataNBT data = tool.getPersistentData();
        if (data.getInt(STACKS_KEY) <= 0) {
            return;
        }
        int decay = data.getInt(DECAY_KEY) + 1;
        if (decay < DECAY_TICKS) {
            data.putInt(DECAY_KEY, decay);
            return;
        }
        data.remove(TARGET_KEY);
        data.remove(STACKS_KEY);
        data.putInt(DECAY_KEY, 0);
        if (tool instanceof ToolStack toolStack) {
            toolStack.updateStack(stack);
        }
    }

    private static void triggerTremor(LivingEntity center, LivingEntity attacker) {
        Level level = center.level();
        DamageSource source = TcdexDamageSources.kinetic(attacker);
        DamageHelper.hurtAndResetIFrames(center, source, BURST_DAMAGE);
        for (LivingEntity entity : level.getEntitiesOfClass(
                LivingEntity.class,
                center.getBoundingBox().inflate(BURST_RADIUS),
                e -> e != center && e.isAlive() && !(e instanceof Player))) {
            DamageHelper.hurtAndResetIFrames(entity, source, BURST_DAMAGE);
            entity.knockback(KNOCKBACK, center.getX() - entity.getX(), center.getZ() - entity.getZ());
        }
        level.playSound(null, center.getX(), center.getY(), center.getZ(),
                SoundEvents.GENERIC_EXPLODE, SoundSource.HOSTILE, 0.8F, 1.2F);
        if (level instanceof ServerLevel serverLevel) {
            serverLevel.sendParticles(ParticleTypes.EXPLOSION,
                    center.getX(), center.getY() + 0.3, center.getZ(), 12, 0.5, 0.1, 0.5, 0.05);
            serverLevel.sendParticles(ParticleTypes.CRIT,
                    center.getX(), center.getY() + 0.5, center.getZ(), 20, 0.4, 0.2, 0.4, 0.3);
        }
    }

    private static boolean canModified(IToolStackView tool) {
        return ToolType.from(tool.getItem(), CAN_BE_USE_ON_TYPES) != null;
    }
}
