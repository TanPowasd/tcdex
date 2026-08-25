package org.tp.tcdex.shield;

import net.minecraft.nbt.CompoundTag;
import net.minecraft.world.damagesource.DamageSource;
import net.minecraft.world.entity.player.Player;
import net.minecraft.world.entity.Entity;
import net.minecraft.world.item.ItemStack;
import net.minecraftforge.event.TickEvent;
import net.minecraftforge.event.entity.living.LivingHurtEvent;
import net.minecraftforge.eventbus.api.EventPriority;
import net.minecraftforge.eventbus.api.SubscribeEvent;
import net.minecraftforge.fml.common.Mod;
import net.minecraftforge.network.PacketDistributor;
import org.tp.tcdex.Tcdex;
import org.tp.tcdex.damage.ModDamageSources;
import org.tp.tcdex.energy.ElementEnergyManager;
import org.tp.tcdex.api.TcdexTools;
import org.tp.tcdex.modifier.elemental.IElementalEntity;
import org.tp.tcdex.network.PacketHandler;
import org.tp.tcdex.affinity.AffinityResonanceManager;
import org.tp.tcdex.network.PlayerStateSyncPacket;

import java.util.HashSet;
import java.util.Set;
import java.util.UUID;
import org.tp.tcdex.element.Element;

/**
 * 玩家护盾事件：受击扣盾 / 攻击记录 / 每 tick 回复 / 定期同步客户端。
 *
 * <p><b>护盾对元素与动能伤害同样生效</b>。旧实现跳过<b>所有</b> TCDEX 伤害类型，
 * 而玩家攻击转化又会把伤害改写成 {@code tcdex:*}——两者叠加的结果是玩家护盾
 * 对本 mod 自己的整套伤害体系完全无效，只能吸收摔落之类的原版伤害。
 * 现在只跳过<b>派生伤害</b>（自身 DoT、反应/连携派生），因为那类伤害
 * 语义上是「持续侵蚀」而非「一次受击」，不应被护盾吸收也不应重置脱战计时。</p>
 */
@Mod.EventBusSubscriber(modid = Tcdex.MODID, bus = Mod.EventBusSubscriber.Bus.FORGE)
public class PlayerShieldEvents {

    /** 状态变化待同步的玩家（每 10 tick 统一发包） */
    private static final Set<UUID> DIRTY = new HashSet<>();

    /** 客户端同步间隔（tick） */
    private static final int SYNC_INTERVAL = 10;

    @SubscribeEvent(priority = EventPriority.HIGHEST)
    public static void onLivingHurt(LivingHurtEvent event) {
        if (event.getEntity().level().isClientSide || event.isCanceled()) {
            return;
        }
        // 派生伤害（灼烧/月蚀 DoT、反应与连携的派生伤害）不走护盾，也不重置脱战计时
        if (ModDamageSources.isDerivedDamage(event.getSource())) {
            return;
        }

        long now = event.getEntity().level().getGameTime();

        // 攻击者记录（玩家攻击重置脱战计时）
        if (event.getSource().getEntity() instanceof Player attacker) {
            PlayerShieldManager.markAttack(attacker, now);
        }

        // 玩家受击：重置脱战计时并优先扣护盾
        if (event.getEntity() instanceof Player target) {
            PlayerShieldManager.markHurt(target, now);
            if (!PlayerShieldManager.isEnabled()) {
                return;
            }
            float shieldBefore = PlayerShieldManager.getShield(target);
            if (shieldBefore <= 0) {
                return;
            }
            float overflow = PlayerShieldManager.absorbDamage(target, event.getAmount());
            // 护盾破碎（从有到无）：派发 PLAYER_SHIELD_BREAK hook（词条可减免溢出/触发联动）
            if (PlayerShieldManager.getShield(target) <= 0) {
                overflow = dispatchShieldBreak(target, event.getSource(), overflow);
            }
            if (overflow <= 0) {
                event.setCanceled(true); // 护盾全吸收（含破碎 hook 完全格挡溢出）
            } else {
                event.setAmount(overflow); // 溢出部分继续结算到生命
            }
            DIRTY.add(target.getUUID());
        }
    }

    // ===== PLAYER_SHIELD_BREAK hook 派发 =====

    /**
     * 玩家护盾破碎派发：先链式调整溢出伤害（所有词条），再链式触发破碎回调（所有词条）。
     *
     * @return 调整后的溢出伤害（&lt;=0 = 本击被完全格挡，事件取消）
     */
    private static float dispatchShieldBreak(Player player, DamageSource source, float overflow) {
        if (TcdexTools.isAvailable()) {
            var bridge = TcdexTools.bridge();
            overflow = bridge.modifyBreakOverflow(player, source, overflow);
            bridge.onPlayerShieldBreak(player, source, overflow);
        }
        return overflow;
    }

    @SubscribeEvent
    public static void onPlayerTick(TickEvent.PlayerTickEvent event) {
        if (event.phase != TickEvent.Phase.END || event.player.level().isClientSide) {
            return;
        }
        Player player = event.player;
        long now = player.level().getGameTime();

        // 脱战自动回复护盾
        PlayerShieldManager.tickRegen(player, now);
        if (PlayerShieldManager.getShield(player) < PlayerShieldManager.getMaxShield(player)) {
            DIRTY.add(player.getUUID());
        }
        // HUD 状态存在即同步（急切 buff/冷却、万般皆允、元素状态）
        if (hasHudStates(player, now)) {
            DIRTY.add(player.getUUID());
        }

        // 每 SYNC_INTERVAL tick 向客户端同步一次（状态变化时）
        if (now % SYNC_INTERVAL == 0 && DIRTY.remove(player.getUUID())) {
            syncState(player);
        }
    }

    /** 玩家登出：移除脏标记，避免 UUID 条目在静态集合里累积 */
    @SubscribeEvent
    public static void onPlayerLoggedOut(net.minecraftforge.event.entity.player.PlayerEvent.PlayerLoggedOutEvent event) {
        DIRTY.remove(event.getEntity().getUUID());
    }

    /** 是否有需要 HUD 显示的状态 */
    private static boolean hasHudStates(Player player, long now) {
        CompoundTag data = player.getPersistentData();
        if (data.getLong("tcdex_eager_buff_until") > now || data.getLong("tcdex_eager_cooldown_until") > now) {
            return true;
        }
        if (player.hasEffect(org.tp.tcdex.effect.TcdexEffects.DEVOUR.get())) {
            return true;
        }
        if (!IElementalEntity.of(player).getAllElementStates().isEmpty()) {
            return true;
        }
        // 超越（玩家基础机制）：能量未空或激活中
        if (org.tp.tcdex.transcendence.TranscendenceManager.getLightEnergy(player) > 0
                || org.tp.tcdex.transcendence.TranscendenceManager.getDarkEnergy(player) > 0
                || org.tp.tcdex.transcendence.TranscendenceManager.getActiveTicks(player, now) > 0) {
            return true;
        }
        // 元素能量条：开启 HUD 时持续同步，避免爆发后残留旧值
        if (ElementEnergyManager.getEnergy(player) > 0 || org.tp.tcdex.Config.elementEnergyHud) {
            return true;
        }
        ItemStack mainHand = player.getMainHandItem();
        if (TcdexTools.isAvailable() && TcdexTools.bridge().isTinkersTool(mainHand)) {
            var bridge = TcdexTools.bridge();
            if (!bridge.getApMode(mainHand).isEmpty()
                    || bridge.getApSin(mainHand) > 0
                    || bridge.getApCombo(mainHand) > 0) {
                return true;
            }
        }
        return false;
    }

    /** 收集全部 HUD 状态并发给客户端 */
    private static void syncState(Player player) {
        long now = player.level().getGameTime();
        CompoundTag data = player.getPersistentData();

        // 急切刀锋（玩家 persistentData）
        int eagerBuff = (int) Math.max(0, data.getLong("tcdex_eager_buff_until") - now);
        int eagerCooldown = (int) Math.max(0, data.getLong("tcdex_eager_cooldown_until") - now);

        // 万般皆允（主手工具持久 NBT）
        byte apMode = 0;
        float apForbidden = 0;
        int apSin = 0;
        int apCombo = 0;
        ItemStack mainHand = player.getMainHandItem();
        if (TcdexTools.isAvailable() && TcdexTools.bridge().isTinkersTool(mainHand)) {
            var bridge = TcdexTools.bridge();
            String mode = bridge.getApMode(mainHand);
            if ("yun".equals(mode)) {
                apMode = 2;
            } else if ("xu".equals(mode)) {
                apMode = 1;
            }
            apForbidden = bridge.getApForbidden(mainHand);
            apSin = bridge.getApSin(mainHand);
            apCombo = bridge.getApCombo(mainHand);
        }

        // 吞噬 buff（剩余 tick）
        int devourTicks = 0;
        net.minecraft.world.effect.MobEffectInstance devour = player.getEffect(org.tp.tcdex.effect.TcdexEffects.DEVOUR.get());
        if (devour != null) {
            devourTicks = devour.getDuration();
        }

        org.tp.tcdex.element.Element currentBurst = ElementEnergyManager.getCurrentElement(player);
        String burstElementId = currentBurst != null ? currentBurst.getId() : "";

        PacketHandler.CHANNEL.send(PacketDistributor.PLAYER.with(() -> (net.minecraft.server.level.ServerPlayer) player),
                new PlayerStateSyncPacket(
                        PlayerShieldManager.getShield(player),
                        PlayerShieldManager.getMaxShield(player),
                        eagerBuff, eagerCooldown,
                        apMode, apForbidden, apSin, apCombo,
                        devourTicks,
                        org.tp.tcdex.transcendence.TranscendenceManager.getLightEnergy(player),
                        org.tp.tcdex.transcendence.TranscendenceManager.getDarkEnergy(player),
                        org.tp.tcdex.transcendence.TranscendenceManager.getActiveTicks(player, now),
                        ElementEnergyManager.getEnergy(player),
                        ElementEnergyManager.MAX_ENERGY,
                        ElementEnergyManager.getRechargeEfficiency(player),
                        burstElementId,
                        IElementalEntity.of(player).getAllElementStates(),
                        AffinityResonanceManager.getActive(player).stream()
                                .map(r -> r.name())
                                .toList()));
    }
}
