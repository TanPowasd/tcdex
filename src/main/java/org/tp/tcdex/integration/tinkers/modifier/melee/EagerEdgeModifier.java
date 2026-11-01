package org.tp.tcdex.integration.tinkers.modifier.melee;

import net.minecraft.network.chat.Component;
import net.minecraft.resources.ResourceLocation;
import net.minecraft.world.entity.LivingEntity;
import net.minecraft.world.entity.player.Player;
import net.minecraft.world.item.ItemStack;
import net.minecraft.world.level.Level;
import net.minecraft.world.phys.Vec3;
import org.tp.tcdex.core.TcdexConstants;
import org.tp.tcdex.core.util.PlayerTargeting;
import org.tp.tcdex.integration.tinkers.modifier.base.TcdexBaseModifier;
import org.tp.tcdex.state.player.PlayerCombatCapability;
import org.tp.tcdex.state.player.PlayerCombatProfile;
import slimeknights.tconstruct.library.modifiers.ModifierEntry;
import slimeknights.tconstruct.library.modifiers.ModifierId;
import slimeknights.tconstruct.library.modifiers.ModifierManager;
import slimeknights.tconstruct.library.tools.context.ToolAttackContext;
import slimeknights.tconstruct.library.tools.nbt.IToolStackView;

import javax.annotation.Nullable;

/**
 * 急切刀锋 (eager_edge)：切换到该武器后 3 秒内下次近战攻击突进至目标面前（冷却 5 秒，带视线遮挡防穿模校验）。
 *
 * <p>玩家级时间戳统一托管在 {@link PlayerCombatProfile} 中，彻底告别裸 {@code player.getPersistentData()}。</p>
 */
public class EagerEdgeModifier extends TcdexBaseModifier {

    private static final ResourceLocation EAGER_WAS_HELD_KEY = TcdexConstants.id("eager_was_held");

    public static final int BUFF_DURATION_TICKS = 60;
    public static final int COOLDOWN_TICKS = 100;
    private static final double DASH_DISTANCE = 5.0;
    private static final double TARGET_FRONT_DISTANCE = 0.5;

    public static void registerModifier(ModifierManager.ModifierRegistrationEvent event) {
        event.registerStatic(new ModifierId(TcdexConstants.MODID, "eager_edge"), new EagerEdgeModifier());
    }

    @Override
    public Component getDisplayName(int level) {
        return super.getDisplayName();
    }

    @Override
    protected void modifierOnInventoryTick(IToolStackView tool, ModifierEntry modifier, Level world,
                                           LivingEntity holder, int itemSlot, boolean isSelected,
                                           boolean isCorrectSlot, ItemStack stack) {
        if (world.isClientSide || !(holder instanceof Player player)) {
            return;
        }
        PlayerCombatProfile profile = PlayerCombatCapability.getOrNull(player);
        if (profile == null) {
            return;
        }

        long now = world.getGameTime();
        long cooldownUntil = profile.eagerCooldownUntil();
        long buffUntil = profile.eagerBuffUntil();

        if (cooldownUntil != PlayerCombatProfile.NEVER_TICK && cooldownUntil <= now) {
            profile.setEagerCooldownUntil(PlayerCombatProfile.NEVER_TICK);
            cooldownUntil = PlayerCombatProfile.NEVER_TICK;
        }
        if (buffUntil != PlayerCombatProfile.NEVER_TICK && buffUntil <= now) {
            profile.setEagerBuffUntil(PlayerCombatProfile.NEVER_TICK);
        }

        boolean wasHeld = tool.getPersistentData().getBoolean(EAGER_WAS_HELD_KEY);
        if (isCorrectSlot && !wasHeld && cooldownUntil <= now) {
            profile.setEagerBuffUntil(now + BUFF_DURATION_TICKS);
        }
        tool.getPersistentData().putBoolean(EAGER_WAS_HELD_KEY, isCorrectSlot);
    }

    @Override
    protected void modifierAfterMeleeHit(IToolStackView tool, ModifierEntry modifier,
                                         ToolAttackContext context, float damageDealt) {
        LivingEntity attacker = context.getAttacker();
        if (!(attacker instanceof Player player) || attacker.level().isClientSide) {
            return;
        }
        PlayerCombatProfile profile = PlayerCombatCapability.getOrNull(player);
        if (profile == null) {
            return;
        }

        long now = attacker.level().getGameTime();
        if (profile.eagerBuffUntil() <= now || profile.eagerCooldownUntil() > now) {
            return;
        }

        Vec3 destination = resolveDash(player, context.getLivingTarget());
        if (destination == null) {
            return;
        }
        player.teleportTo(destination.x, destination.y, destination.z);

        profile.setEagerCooldownUntil(now + COOLDOWN_TICKS);
        profile.setEagerBuffUntil(PlayerCombatProfile.NEVER_TICK);
    }

    @Nullable
    private static Vec3 resolveDash(Player player, @Nullable LivingEntity target) {
        Vec3 origin = player.getEyePosition();
        Vec3 destination;
        if (target != null) {
            Vec3 toTarget = target.position().subtract(player.position());
            if (toTarget.lengthSqr() <= 0.0001) {
                return null;
            }
            Vec3 direction = toTarget.normalize();
            destination = new Vec3(
                    target.getX() - direction.x * TARGET_FRONT_DISTANCE,
                    target.getY(),
                    target.getZ() - direction.z * TARGET_FRONT_DISTANCE);
        } else {
            destination = player.position().add(player.getLookAngle().scale(DASH_DISTANCE));
        }
        Vec3 destinationEye = destination.add(0, player.getEyeHeight(), 0);
        return PlayerTargeting.hasClearLineOfSight(player.level(), origin, destinationEye) ? destination : null;
    }
}
