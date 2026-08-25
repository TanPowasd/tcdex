package org.tp.tcdex.light;

import net.minecraft.world.entity.Entity;
import net.minecraft.world.entity.LivingEntity;
import net.minecraft.world.entity.player.Player;
import net.minecraft.world.item.ItemStack;
import net.minecraftforge.event.entity.EntityJoinLevelEvent;
import net.minecraftforge.event.entity.living.LivingDamageEvent;
import net.minecraftforge.event.entity.player.PlayerInteractEvent;
import net.minecraftforge.eventbus.api.SubscribeEvent;
import net.minecraftforge.fml.common.Mod;
import net.minecraft.network.chat.Component;
import org.tp.tcdex.ModItems;
import org.tp.tcdex.Tcdex;

import java.util.Locale;

/**
 * 光等系统事件：怪物生成锁定光等、光等差伤害修正、光之精华灌注。
 *
 * <p>指令树已迁出到 {@code org.tp.tcdex.command.TcdexCommands}，
 * 客户端 HUD 与 Tooltip 迁出到 {@link LightLevelClientEvents}——
 * 本类此前 655 行里混着命令注册、伤害事件、右键灌注与一个嵌套客户端类。</p>
 */
@Mod.EventBusSubscriber(modid = Tcdex.MODID, bus = Mod.EventBusSubscriber.Bus.FORGE)
public class LightLevelEvents {

    /** 怪物生成时锁定基础光等（写入实体持久数据，之后不再随位置变化） */
    @SubscribeEvent
    public static void onEntityJoinLevel(EntityJoinLevelEvent event) {
        Entity entity = event.getEntity();
        if (entity.level().isClientSide) {
            return;
        }
        if (entity instanceof LivingEntity living && LightLevelManager.isMonster(living)) {
            var data = living.getPersistentData();
            if (!data.contains(LightLevelManager.MONSTER_BASE_LIGHT_TAG)) {
                data.putInt(LightLevelManager.MONSTER_BASE_LIGHT_TAG,
                        LightLevelManager.rollMonsterSpawnLight(event.getLevel(), living.blockPosition(), living));
            }
        }
    }

    /** 根据玩家/怪物光等差值修正最终伤害 */
    @SubscribeEvent
    public static void onLivingDamage(LivingDamageEvent event) {
        LivingEntity target = event.getEntity();
        if (target.level().isClientSide) {
            return;
        }
        if (!(event.getSource().getEntity() instanceof LivingEntity attacker)) {
            return;
        }

        // 怪物攻击玩家
        if (target instanceof Player targetPlayer && !(attacker instanceof Player)) {
            int playerLight = LightLevelManager.getPlayerArmorLightLevel(targetPlayer);
            int monsterLight = LightLevelManager.getMonsterLightLevel(attacker);
            float multiplier = LightLevelManager.getTakenDamageMultiplier(monsterLight, playerLight);
            float original = event.getAmount();
            event.setAmount(original * multiplier);
            debugTaken(targetPlayer, attacker, monsterLight, playerLight, multiplier, original, event.getAmount());
            return;
        }

        // 玩家攻击怪物
        if (attacker instanceof Player attackerPlayer && !(target instanceof Player)) {
            int attackLight = LightLevelManager.getPlayerAttackLightLevel(attackerPlayer);
            int monsterLight = LightLevelManager.getMonsterLightLevel(target);
            float multiplier = LightLevelManager.getDealtDamageMultiplier(attackLight, monsterLight);
            float original = event.getAmount();
            event.setAmount(original * multiplier);
            debugDealt(attackerPlayer, target, attackLight, monsterLight, multiplier, original, event.getAmount());
        }
    }

    /** 光之精华灌注：主手/副手分别为精华与匠魂装备时，消耗精华提升光等 */
    @SubscribeEvent
    public static void onRightClickItem(PlayerInteractEvent.RightClickItem event) {
        Player player = event.getEntity();
        if (player.level().isClientSide) {
            return;
        }
        ItemStack mainHand = player.getMainHandItem();
        ItemStack offHand = player.getOffhandItem();
        boolean mainIsEssence = mainHand.is(ModItems.LIGHT_ESSENCE.get());
        boolean offIsEssence = offHand.is(ModItems.LIGHT_ESSENCE.get());

        if (mainIsEssence && LightLevelManager.isTinkersToolOrArmor(offHand)) {
            LightLevelManager.addInfusionLevel(offHand, 1);
            mainHand.shrink(1);
            event.setCanceled(true);
            return;
        }
        if (offIsEssence && LightLevelManager.isTinkersToolOrArmor(mainHand)) {
            LightLevelManager.addInfusionLevel(mainHand, 1);
            offHand.shrink(1);
            event.setCanceled(true);
        }
    }

    // ===== 调试输出 =====

    private static void debugTaken(Player player, LivingEntity attacker, int monsterLight, int playerLight,
                                   float multiplier, float original, float actual) {
        if (!LightLevelManager.isDebugEnabled()) {
            return;
        }
        player.sendSystemMessage(Component.literal(String.format(Locale.ROOT,
                "[光等调试] 怪物攻击玩家 | %s → %s | 怪物光等 %d vs 玩家护甲光等 %d | 修正 ×%.2f | %.2f → %.2f",
                attacker.getDisplayName().getString(), player.getDisplayName().getString(),
                monsterLight, playerLight, multiplier, original, actual)));
    }

    private static void debugDealt(Player player, LivingEntity target, int attackLight, int monsterLight,
                                   float multiplier, float original, float actual) {
        if (!LightLevelManager.isDebugEnabled()) {
            return;
        }
        player.sendSystemMessage(Component.literal(String.format(Locale.ROOT,
                "[光等调试] 玩家攻击怪物 | %s → %s | 攻击光等 %d vs 怪物光等 %d | 修正 ×%.2f | %.2f → %.2f",
                player.getDisplayName().getString(), target.getDisplayName().getString(),
                attackLight, monsterLight, multiplier, original, actual)));
    }
}
