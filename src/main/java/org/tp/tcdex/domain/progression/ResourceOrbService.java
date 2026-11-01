package org.tp.tcdex.domain.progression;

import net.minecraft.world.entity.LivingEntity;
import net.minecraft.world.entity.item.ItemEntity;
import net.minecraft.world.entity.player.Player;
import net.minecraft.world.item.Item;
import net.minecraft.world.item.ItemStack;
import net.minecraft.world.level.Level;
import org.tp.tcdex.core.registry.TcdexItems;
import org.tp.tcdex.domain.element.ElementResistanceService;

/**
 * 元素能量球与光能微粒掉落与拾取充能服务。
 */
public final class ResourceOrbService {

    public static final float ENERGY_ORB_AMOUNT = 5.0f;
    public static final int ENERGY_ORB_MIN = 1;
    public static final int ENERGY_ORB_MAX = 3;

    public static final float LIGHT_ORB_CHANCE = 0.25f;
    public static final float LIGHT_ORB_TRANSCENDENCE = 5.0f;
    public static final float LIGHT_ORB_ENERGY = 5.0f;

    private ResourceOrbService() {
    }

    public static void dropMonsterOrbs(LivingEntity entity) {
        if (entity == null || entity.level().isClientSide
                || entity instanceof Player || !ElementResistanceService.isMonster(entity)) {
            return;
        }
        Level level = entity.level();
        int energyCount = ENERGY_ORB_MIN + level.random.nextInt(ENERGY_ORB_MAX - ENERGY_ORB_MIN + 1);
        for (int i = 0; i < energyCount; i++) {
            dropOrb(level, entity, TcdexItems.ELEMENT_ENERGY_ORB.get());
        }
        if (level.random.nextFloat() < LIGHT_ORB_CHANCE) {
            dropOrb(level, entity, TcdexItems.LIGHT_ORB.get());
        }
    }

    private static void dropOrb(Level level, LivingEntity source, Item item) {
        level.addFreshEntity(new ItemEntity(level,
                source.getX(), source.getY() + 0.5, source.getZ(),
                new ItemStack(item)));
    }

    /**
     * 服务端拾取处理：若拾取的是能量球或光能微粒则充能并销毁实体，返回 {@code true} 表示需要取消原版入包事件。
     */
    public static boolean tryConsumePickup(Player player, ItemEntity itemEntity) {
        if (player == null || itemEntity == null || player.level().isClientSide) {
            return false;
        }
        ItemStack stack = itemEntity.getItem();
        if (stack.isEmpty()) {
            return false;
        }
        Item item = stack.getItem();
        if (item == TcdexItems.ELEMENT_ENERGY_ORB.get()) {
            ElementEnergyService.addEnergy(player,
                    ENERGY_ORB_AMOUNT * ElementEnergyService.getRechargeEfficiency(player));
        } else if (item == TcdexItems.LIGHT_ORB.get()) {
            TranscendenceService.gainEnergy(player, null, 0.0f, 0.0f, LIGHT_ORB_TRANSCENDENCE);
            ElementEnergyService.addEnergy(player,
                    LIGHT_ORB_ENERGY * ElementEnergyService.getRechargeEfficiency(player));
        } else {
            return false;
        }
        itemEntity.discard();
        return true;
    }
}
