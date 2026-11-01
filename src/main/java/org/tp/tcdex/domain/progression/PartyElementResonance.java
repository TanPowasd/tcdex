package org.tp.tcdex.domain.progression;

import net.minecraft.world.effect.MobEffectInstance;
import net.minecraft.world.effect.MobEffects;
import net.minecraft.world.entity.player.Player;
import org.tp.tcdex.api.element.Element;
import org.tp.tcdex.api.element.Elements;

import java.util.HashMap;
import java.util.List;
import java.util.Map;

/**
 * 队伍元素共鸣：扫描 12 格内存活玩家当前主元素（排除棱镜与潮汐），赋予短时团队增益。
 */
public final class PartyElementResonance {

    public static final double SCAN_RADIUS = 12.0;
    public static final int BUFF_DURATION = 100;
    public static final int TICK_INTERVAL = 40;

    private PartyElementResonance() {
    }

    public static void tickPlayer(Player player) {
        if (player == null || player.level().isClientSide || player.tickCount % TICK_INTERVAL != 0) {
            return;
        }
        List<Player> nearby = player.level().getEntitiesOfClass(
                Player.class,
                player.getBoundingBox().inflate(SCAN_RADIUS),
                Player::isAlive
        );
        if (nearby.size() < 2) {
            return;
        }

        Map<Element, Integer> counts = new HashMap<>();
        for (Player member : nearby) {
            Element el = ElementEnergyService.getCurrentElement(member);
            if (el != null && !Elements.PRISM.equals(el) && !Elements.TIDE.equals(el)) {
                counts.merge(el, 1, Integer::sum);
            }
        }
        if (counts.isEmpty()) {
            return;
        }

        if (counts.getOrDefault(Elements.SOLAR, 0) >= 2) {
            player.addEffect(new MobEffectInstance(MobEffects.DAMAGE_BOOST, BUFF_DURATION, 0, false, true));
        }
        if (counts.getOrDefault(Elements.ARC, 0) >= 2) {
            player.addEffect(new MobEffectInstance(MobEffects.MOVEMENT_SPEED, BUFF_DURATION, 0, false, true));
        }
        if (counts.getOrDefault(Elements.VOID, 0) >= 2) {
            player.addEffect(new MobEffectInstance(MobEffects.DAMAGE_RESISTANCE, BUFF_DURATION, 0, false, true));
        }
        if (counts.getOrDefault(Elements.STASIS, 0) >= 2) {
            player.addEffect(new MobEffectInstance(MobEffects.ABSORPTION, BUFF_DURATION, 0, false, true));
        }
        if (counts.getOrDefault(Elements.STRAND, 0) >= 2) {
            player.addEffect(new MobEffectInstance(MobEffects.REGENERATION, BUFF_DURATION, 0, false, true));
        }
        if (counts.getOrDefault(Elements.SINKSTAR, 0) >= 2) {
            player.addEffect(new MobEffectInstance(MobEffects.DAMAGE_RESISTANCE, BUFF_DURATION, 1, false, true));
        }
        if (counts.getOrDefault(Elements.MISTFLOW, 0) >= 2) {
            player.addEffect(new MobEffectInstance(MobEffects.MOVEMENT_SPEED, BUFF_DURATION, 1, false, true));
            player.addEffect(new MobEffectInstance(MobEffects.JUMP, BUFF_DURATION, 0, false, true));
        }
        if (counts.size() >= 4) {
            player.addEffect(new MobEffectInstance(MobEffects.DAMAGE_BOOST, BUFF_DURATION, 0, false, true));
            player.addEffect(new MobEffectInstance(MobEffects.MOVEMENT_SPEED, BUFF_DURATION, 0, false, true));
        }
    }
}
