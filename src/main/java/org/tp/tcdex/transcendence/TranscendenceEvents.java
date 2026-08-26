package org.tp.tcdex.transcendence;

import net.minecraft.world.damagesource.DamageSource;
import net.minecraft.world.entity.Entity;
import net.minecraft.world.entity.player.Player;
import net.minecraft.world.entity.projectile.Projectile;
import net.minecraftforge.event.entity.living.LivingDeathEvent;
import net.minecraftforge.event.entity.living.LivingHurtEvent;
import net.minecraftforge.eventbus.api.EventPriority;
import net.minecraftforge.eventbus.api.SubscribeEvent;
import net.minecraftforge.fml.common.Mod;
import org.tp.tcdex.Tcdex;
import org.tp.tcdex.damage.ModDamageSources;
import org.tp.tcdex.element.Element;
import org.tp.tcdex.energy.ElementEnergyManager;
import org.tp.tcdex.weapon.PlayerAttackElement;

import javax.annotation.Nullable;

/**
 * 超越能量积累事件（玩家基础机制，无词条依赖）：
 * <ul>
 *   <li>玩家攻击命中（近战/远程）→ 按攻击元素积累（光系/暗系/棱镜/动能）</li>
 *   <li>玩家击杀 → 额外获得击杀奖励能量</li>
 * </ul>
 *
 * <p>攻击元素判定统一走 {@link PlayerAttackElement}，与伤害系统、元素爆发系统
 * 使用同一份优先级链（此前三处各写一份，动能与五项之力的判定并不一致）。</p>
 *
 * <p><b>不对派生伤害重复计能</b>：反应/连携/DoT 产生的伤害若也进入本处，
 * 一次引爆就能把双槽瞬间充满。</p>
 */
@Mod.EventBusSubscriber(modid = Tcdex.MODID, bus = Mod.EventBusSubscriber.Bus.FORGE)
public class TranscendenceEvents {

    private TranscendenceEvents() {
    }

    @SubscribeEvent(priority = EventPriority.NORMAL)
    public static void onPlayerAttackHit(LivingHurtEvent event) {
        if (event.getEntity().level().isClientSide || event.isCanceled()) {
            return;
        }
        if (ModDamageSources.isDerivedDamage(event.getSource())) {
            return;
        }
        Player player = eventPlayer(event.getSource());
        if (player == null || player == event.getEntity()) {
            return;
        }
        Element element = PlayerAttackElement.resolve(player).element();
        TranscendenceManager.gainEnergy(player, element,
                TranscendenceManager.HIT_GAIN, TranscendenceManager.HIT_GAIN_PRISM,
                TranscendenceManager.HIT_GAIN_OTHER);
        ElementEnergyManager.onPlayerAttack(player, element);
    }

    @SubscribeEvent(priority = EventPriority.NORMAL)
    public static void onPlayerKill(LivingDeathEvent event) {
        if (event.getEntity().level().isClientSide) {
            return;
        }
        // 派生伤害（连携引爆/残响/反应）击杀不给玩家充能——否则一次 AOE
        // 击杀多只怪会让超越/元素能量双槽瞬间充满（与 onPlayerAttackHit 同守卫）。
        if (ModDamageSources.isDerivedDamage(event.getSource())) {
            return;
        }
        Player player = eventPlayer(event.getSource());
        if (player == null || player == event.getEntity()) {
            return;
        }
        Element element = PlayerAttackElement.resolve(player).element();
        TranscendenceManager.gainEnergy(player, element,
                TranscendenceManager.KILL_GAIN, TranscendenceManager.KILL_GAIN_PRISM,
                TranscendenceManager.KILL_GAIN_OTHER);
        ElementEnergyManager.onPlayerKill(player, element);
    }

    /** 伤害来源 → 玩家（近战本人 / 弹射物归属者 / 间接归属者） */
    @Nullable
    private static Player eventPlayer(DamageSource source) {
        Entity direct = source.getDirectEntity();
        if (direct instanceof Player p) {
            return p;
        }
        if (direct instanceof Projectile projectile && projectile.getOwner() instanceof Player p) {
            return p;
        }
        // 元素伤害/破盾爆炸等以玩家为 causingEntity 的间接伤害
        return source.getEntity() instanceof Player p ? p : null;
    }
}
