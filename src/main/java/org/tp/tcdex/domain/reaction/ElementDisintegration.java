package org.tp.tcdex.domain.reaction;

import net.minecraft.server.level.ServerLevel;
import net.minecraft.sounds.SoundEvents;
import net.minecraft.sounds.SoundSource;
import net.minecraft.world.entity.LivingEntity;
import net.minecraft.world.entity.player.Player;
import net.minecraft.world.level.Level;
import org.slf4j.Logger;
import org.slf4j.LoggerFactory;
import org.tp.tcdex.api.element.Element;
import org.tp.tcdex.core.debug.TcdexDebug;
import org.tp.tcdex.domain.damage.DamageHelper;
import org.tp.tcdex.state.entity.ElementStatus;
import org.tp.tcdex.state.entity.ElementalEntityAccess;
import org.tp.tcdex.state.entity.EntityElementalComponent;

import java.util.ArrayList;
import java.util.List;
import java.util.Map;

/**
 * 元素崩解机制：非玩家目标同时携带 &ge; 3 种元素附着且总附着量 &ge; 2.0 时，
 * 一次性消耗全部附着（保留关键词层数）并造成范围派生混合元素爆发。
 */
public final class ElementDisintegration {

    private static final Logger LOGGER = LoggerFactory.getLogger(ElementDisintegration.class);

    public static final int MIN_ELEMENT_COUNT = 3;
    public static final float MIN_TOTAL_AURA = 2.0f;
    public static final float DAMAGE_PER_AURA = 4.0f;
    public static final float RADIUS = 3.0f;
    public static final long COOLDOWN_TICKS = 40L;

    private ElementDisintegration() {
    }

    public static void tryDisintegrate(LivingEntity self) {
        Level level = self.level();
        if (self instanceof Player || level.isClientSide) {
            return;
        }
        EntityElementalComponent comp = ElementalEntityAccess.of(self);
        long now = level.getGameTime();
        long lastDisintegration = comp.lastDisintegrationTime();
        if (lastDisintegration != Long.MIN_VALUE && now - lastDisintegration < COOLDOWN_TICKS) {
            return;
        }

        Element dominant = null;
        float maxAura = 0.0f;
        float totalAura = 0.0f;
        int auraCount = 0;

        for (Map.Entry<Element, ElementStatus> entry : comp.statesView().entrySet()) {
            float aura = entry.getValue().aura();
            if (aura <= 0.0f) {
                continue;
            }
            auraCount++;
            totalAura += aura;
            if (aura > maxAura) {
                maxAura = aura;
                dominant = entry.getKey();
            }
        }

        if (auraCount < MIN_ELEMENT_COUNT || totalAura < MIN_TOTAL_AURA || dominant == null) {
            return;
        }

        List<Element> toConsume = new ArrayList<>(auraCount);
        for (Map.Entry<Element, ElementStatus> entry : comp.statesView().entrySet()) {
            if (entry.getValue().aura() > 0.0f) {
                toConsume.add(entry.getKey());
            }
        }
        for (Element el : toConsume) {
            ElementStatus st = comp.getStatus(el);
            if (st != null) {
                comp.consumeAura(el, st.aura());
            }
        }
        comp.setLastDisintegrationTime(now);

        float damage = totalAura * DAMAGE_PER_AURA;
        DamageHelper.derivedElementDamageAround(self, self, dominant, damage, RADIUS);

        if (level instanceof ServerLevel serverLevel) {
            serverLevel.playSound(null, self.getX(), self.getY(), self.getZ(),
                    SoundEvents.GENERIC_EXPLODE, SoundSource.HOSTILE, 0.9F, 1.2F);
            for (Element el : toConsume) {
                serverLevel.sendParticles(el.particle(),
                        self.getX(), self.getY() + 0.8, self.getZ(),
                        14, 0.5, 0.5, 0.5, 0.1);
            }
        }
        if (TcdexDebug.isElementalEnabled()) {
            LOGGER.info("[元素调试] {} 元素崩解: {} 种附着, 总附着 {}, 伤害 {}",
                    self.getDisplayName().getString(), auraCount, Math.round(totalAura), Math.round(damage));
        }
    }
}
