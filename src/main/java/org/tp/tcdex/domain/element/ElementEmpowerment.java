package org.tp.tcdex.domain.element;

import net.minecraft.world.effect.MobEffect;
import net.minecraft.world.effect.MobEffectInstance;
import net.minecraft.world.effect.MobEffects;
import net.minecraft.world.entity.player.Player;
import org.tp.tcdex.api.element.Element;
import org.tp.tcdex.api.element.Elements;

import javax.annotation.Nullable;
import java.util.List;
import java.util.Map;
import java.util.concurrent.ConcurrentHashMap;

/**
 * 元素赋能表：统一驱动「破盾者赋能」与「元素爆发灌注」的短时增益。
 */
public final class ElementEmpowerment {

    public record Empowerment(MobEffect primary, @Nullable MobEffect secondary) {}

    private static final Empowerment GENERIC = new Empowerment(MobEffects.DAMAGE_BOOST, MobEffects.MOVEMENT_SPEED);
    private static final Map<Element, Empowerment> TABLE = new ConcurrentHashMap<>();

    static {
        register(Elements.SOLAR, MobEffects.DAMAGE_BOOST, MobEffects.FIRE_RESISTANCE);
        register(Elements.ARC, MobEffects.MOVEMENT_SPEED, MobEffects.DAMAGE_BOOST);
        register(Elements.VOID, MobEffects.DAMAGE_BOOST, MobEffects.ABSORPTION);
        register(Elements.STASIS, MobEffects.DAMAGE_RESISTANCE, MobEffects.MOVEMENT_SLOWDOWN);
        register(Elements.STRAND, MobEffects.MOVEMENT_SPEED, MobEffects.DAMAGE_BOOST);
        register(Elements.MOON, MobEffects.NIGHT_VISION, MobEffects.DAMAGE_BOOST);
        register(Elements.SINKSTAR, MobEffects.JUMP, MobEffects.DAMAGE_RESISTANCE);
        register(Elements.MISTFLOW, MobEffects.MOVEMENT_SPEED, MobEffects.SLOW_FALLING);
        register(Elements.TIDE, MobEffects.WATER_BREATHING, MobEffects.DAMAGE_RESISTANCE);
        register(Elements.PRISM, MobEffects.DAMAGE_BOOST, MobEffects.ABSORPTION);
        register(Elements.KINETIC, MobEffects.DAMAGE_BOOST, null);
    }

    private ElementEmpowerment() {
    }

    public static void register(Element element, MobEffect primary, @Nullable MobEffect secondary) {
        if (element != null && primary != null) {
            TABLE.put(element, new Empowerment(primary, secondary));
        }
    }

    public static Empowerment get(@Nullable Element element) {
        return element == null ? GENERIC : TABLE.getOrDefault(element, GENERIC);
    }

    public static void apply(@Nullable Player player, @Nullable Element element, int durationTicks) {
        if (player == null || element == null || durationTicks <= 0 || player.level().isClientSide) {
            return;
        }
        Empowerment empowerment = get(element);
        player.addEffect(new MobEffectInstance(empowerment.primary(), durationTicks, 1, false, true));
        if (empowerment.secondary() != null) {
            player.addEffect(new MobEffectInstance(empowerment.secondary(), durationTicks, 0, false, true));
        }
    }

    public static void applyShieldBreak(@Nullable Player breaker, @Nullable Element shieldElement, int durationTicks) {
        apply(breaker, shieldElement, durationTicks);
    }

    public static void applyBurst(@Nullable Player player, @Nullable Element element, int durationTicks) {
        apply(player, element, durationTicks);
    }

    public static List<Element> registeredElements() {
        return List.copyOf(TABLE.keySet());
    }
}
