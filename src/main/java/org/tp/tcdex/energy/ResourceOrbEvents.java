package org.tp.tcdex.energy;

import net.minecraft.world.entity.LivingEntity;
import net.minecraft.world.entity.item.ItemEntity;
import net.minecraft.world.entity.player.Player;
import net.minecraft.world.item.Item;
import net.minecraft.world.item.ItemStack;
import net.minecraft.world.level.Level;
import net.minecraftforge.event.entity.living.LivingDeathEvent;
import net.minecraftforge.event.entity.player.EntityItemPickupEvent;
import net.minecraftforge.eventbus.api.SubscribeEvent;
import net.minecraftforge.fml.common.Mod;
import org.tp.tcdex.ModItems;
import org.tp.tcdex.Tcdex;
import org.tp.tcdex.element.ElementManager;
import org.tp.tcdex.transcendence.TranscendenceManager;

/**
 * 资源球事件：元素能量球与光能微粒的掉落与拾取。
 *
 * <p>两种球此前是两个近乎逐行相同的类（{@code EnergyOrbEvents} / {@code LightOrbEvents}），
 * 现在合并为一个参数化实现。</p>
 *
 * <p><b>拾取必须限服务端</b>：{@code EntityItemPickupEvent} 在两侧都会触发；
 * 旧实现没有 {@code isClientSide} 判断，客户端也会 {@code discard()} 自己的 ItemEntity
 * 并取消事件——服务端那份掉落物仍然存在，产生「视觉上消失但实际还在」的幽灵球，
 * 而充能只在服务端生效，玩家看到的与实际拿到的不一致。</p>
 */
@Mod.EventBusSubscriber(modid = Tcdex.MODID, bus = Mod.EventBusSubscriber.Bus.FORGE)
public final class ResourceOrbEvents {

    /** 元素能量球：每个提供的元素能量 */
    private static final float ENERGY_ORB_AMOUNT = 5.0f;
    /** 元素能量球：怪物死亡掉落数量下限/上限（含） */
    private static final int ENERGY_ORB_MIN = 1;
    private static final int ENERGY_ORB_MAX = 3;

    /** 光能微粒：掉落概率 */
    private static final float LIGHT_ORB_CHANCE = 0.25f;
    /** 光能微粒：提供的超越双槽能量与元素能量 */
    private static final float LIGHT_ORB_TRANSCENDENCE = 5.0f;
    private static final float LIGHT_ORB_ENERGY = 5.0f;

    private ResourceOrbEvents() {
    }

    /** 怪物死亡：掉落元素能量球（必掉 1–3 个）与光能微粒（概率掉落） */
    @SubscribeEvent
    public static void onMonsterDeath(LivingDeathEvent event) {
        LivingEntity entity = event.getEntity();
        Level level = entity.level();
        if (level.isClientSide || entity instanceof Player || !ElementManager.isMonster(entity)) {
            return;
        }
        int energyOrbs = ENERGY_ORB_MIN + level.random.nextInt(ENERGY_ORB_MAX - ENERGY_ORB_MIN + 1);
        for (int i = 0; i < energyOrbs; i++) {
            dropOrb(level, entity, ModItems.ELEMENT_ENERGY_ORB.get());
        }
        if (level.random.nextFloat() < LIGHT_ORB_CHANCE) {
            dropOrb(level, entity, ModItems.LIGHT_ORB.get());
        }
    }

    private static void dropOrb(Level level, LivingEntity source, Item item) {
        level.addFreshEntity(new ItemEntity(level,
                source.getX(), source.getY() + 0.5, source.getZ(),
                new ItemStack(item)));
    }

    /** 拾取：按球类型充能，然后消耗该掉落物（仅服务端） */
    @SubscribeEvent
    public static void onPickup(EntityItemPickupEvent event) {
        Player player = event.getEntity();
        if (player.level().isClientSide) {
            return;
        }
        ItemStack stack = event.getItem().getItem();
        if (stack.isEmpty()) {
            return;
        }
        Item item = stack.getItem();
        if (item == ModItems.ELEMENT_ENERGY_ORB.get()) {
            ElementEnergyManager.addEnergy(player,
                    ENERGY_ORB_AMOUNT * ElementEnergyManager.getRechargeEfficiency(player));
        } else if (item == ModItems.LIGHT_ORB.get()) {
            // 光能微粒：光暗双槽各得少量（元素参数为 null → 走 otherGain 通道）
            TranscendenceManager.gainEnergy(player, null, 0.0f, 0.0f, LIGHT_ORB_TRANSCENDENCE);
            ElementEnergyManager.addEnergy(player,
                    LIGHT_ORB_ENERGY * ElementEnergyManager.getRechargeEfficiency(player));
        } else {
            return;
        }
        event.getItem().discard();
        event.setCanceled(true);
    }
}
