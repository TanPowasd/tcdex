package org.tp.tcdex.integration.tinkers.modifier.melee;

import net.minecraft.nbt.CompoundTag;
import net.minecraft.network.chat.Component;
import net.minecraft.resources.ResourceLocation;
import net.minecraft.world.entity.LivingEntity;
import net.minecraft.world.entity.player.Player;
import net.minecraft.world.item.ItemStack;
import net.minecraft.world.level.Level;
import net.minecraft.world.phys.Vec3;
import org.tp.tcdex.Tcdex;
import org.tp.tcdex.integration.tinkers.modifier.base.TcdexBaseModifier;
import org.tp.tcdex.util.PlayerTargeting;
import slimeknights.tconstruct.library.modifiers.ModifierEntry;
import slimeknights.tconstruct.library.modifiers.ModifierId;
import slimeknights.tconstruct.library.modifiers.ModifierManager;
import slimeknights.tconstruct.library.tools.context.ToolAttackContext;
import slimeknights.tconstruct.library.tools.nbt.IToolStackView;

import javax.annotation.Nullable;

/**
 * 命运2风格词条：急切刀锋（Eager Edge）。
 *
 * <p>切换到武器后获得“急切”Buff，下一次近战命中时突进到目标面前；
 * 若没有目标则向面朝方向突进。突进后进入玩家全局冷却。</p>
 */
public class EagerEdgeModifier extends TcdexBaseModifier {

    /** 切换检测状态存放在工具持久 NBT */
    private static final ResourceLocation EAGER_WAS_HELD_KEY = ResourceLocation.fromNamespaceAndPath(Tcdex.MODID, "eager_was_held");

    private static final String BUFF_UNTIL_KEY = "tcdex_eager_buff_until";
    private static final String COOLDOWN_UNTIL_KEY = "tcdex_eager_cooldown_until";

    /** Buff 持续时间（tick） */
    private static final int BUFF_DURATION_TICKS = 60;
    /** 玩家全局冷却（tick） */
    private static final int COOLDOWN_TICKS = 100;
    /** 无目标时向前突进距离 */
    private static final double DASH_DISTANCE = 5.0;
    /** 有目标时停留在目标面前的距离 */
    private static final double TARGET_FRONT_DISTANCE = 0.5;

    public EagerEdgeModifier() {
    }

    /** 通过 Tinkers 注册事件注册此 Modifier */
    public static void registerModifier(ModifierManager.ModifierRegistrationEvent event) {
        event.registerStatic(new ModifierId(Tcdex.MODID, "eager_edge"), new EagerEdgeModifier());
    }

    /** 无等级词条：显示名不附带等级 */
    @Override
    public Component getDisplayName(int level) {
        return super.getDisplayName();
    }

    @Override
    protected void modifierOnInventoryTick(IToolStackView tool, ModifierEntry modifier, Level world, LivingEntity holder, int itemSlot, boolean isSelected, boolean isCorrectSlot, ItemStack stack) {
        if (world.isClientSide || !(holder instanceof Player player)) {
            return;
        }

        long now = world.getGameTime();
        CompoundTag playerData = player.getPersistentData();

        long cooldownUntil = playerData.getLong(COOLDOWN_UNTIL_KEY);
        long buffUntil = playerData.getLong(BUFF_UNTIL_KEY);

        // 清理过期状态
        if (cooldownUntil <= now) {
            playerData.remove(COOLDOWN_UNTIL_KEY);
        }
        if (buffUntil <= now) {
            playerData.remove(BUFF_UNTIL_KEY);
        }

        // 检测武器是否刚从非手持切换为主手持有
        boolean wasHeld = tool.getPersistentData().getBoolean(EAGER_WAS_HELD_KEY);
        if (isCorrectSlot && !wasHeld && cooldownUntil <= now) {
            playerData.putLong(BUFF_UNTIL_KEY, now + BUFF_DURATION_TICKS);
        }
        tool.getPersistentData().putBoolean(EAGER_WAS_HELD_KEY, isCorrectSlot);
    }

    @Override
    protected void modifierAfterMeleeHit(IToolStackView tool, ModifierEntry modifier, ToolAttackContext context, float damageDealt) {
        LivingEntity attacker = context.getAttacker();
        if (!(attacker instanceof Player player) || attacker.level().isClientSide) {
            return;
        }

        long now = attacker.level().getGameTime();
        CompoundTag playerData = player.getPersistentData();
        long buffUntil = playerData.getLong(BUFF_UNTIL_KEY);
        long cooldownUntil = playerData.getLong(COOLDOWN_UNTIL_KEY);

        // 没有 Buff 或还在冷却中则无法突进
        if (buffUntil <= now || cooldownUntil > now) {
            return;
        }

        Vec3 destination = resolveDash(player, context.getLivingTarget());
        if (destination == null) {
            return; // 路线被阻挡：不消耗 buff，玩家可再尝试
        }
        player.teleportTo(destination.x, destination.y, destination.z);

        playerData.putLong(COOLDOWN_UNTIL_KEY, now + COOLDOWN_TICKS);
        playerData.remove(BUFF_UNTIL_KEY);
    }

    /**
     * 计算突进终点：有目标则冲到目标身前，否则向视线方向冲刺。
     *
     * <p><b>视线遮挡校验</b>：旧实现直接 {@code teleportTo}，玩家可以借急切刀锋
     * 穿墙、穿基岩——这是可复现的位移穿模利用。现在用与准星检测同一套
     * {@link PlayerTargeting#hasClearLineOfSight} 校验路线，被阻挡则本次不位移
     * 且不消耗 buff。</p>
     *
     * @return 终点坐标；被阻挡返回 null
     */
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
        // 以眼高做视线检测（脚部坐标可能嵌在地面里，必然判定为遮挡）
        Vec3 destinationEye = destination.add(0, player.getEyeHeight(), 0);
        return PlayerTargeting.hasClearLineOfSight(player.level(), origin, destinationEye) ? destination : null;
    }
}
