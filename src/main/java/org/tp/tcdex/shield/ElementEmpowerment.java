package org.tp.tcdex.shield;

import net.minecraft.world.effect.MobEffect;
import net.minecraft.world.effect.MobEffectInstance;
import net.minecraft.world.effect.MobEffects;
import net.minecraft.world.entity.player.Player;
import org.tp.tcdex.element.Element;
import org.tp.tcdex.element.Elements;

import javax.annotation.Nullable;
import java.util.HashMap;
import java.util.List;
import java.util.Map;

/**
 * 元素赋能表：把「元素 → 短时增益」的映射集中到一处。
 *
 * <p>元素爆发灌注（{@code ElementEnergyManager.applyBurstEmpowerment}）与
 * 破盾者赋能（{@code ElementalDamageEvents.applyShieldBreakEmpowerment}）原本是两段
 * 各 40 行、逐元素 {@code if/else if} 的<b>完全相同</b>的映射；调整一处必然漏改另一处。
 * 现在统一由本表驱动，附属 Mod 也能通过 {@link #register} 为自定义元素登记赋能。</p>
 *
 * <p>两处唯一的差异是<b>强度</b>：爆发灌注给主效果 amplifier 1，破盾赋能同样如此，
 * 因此共用一张表即可；若日后需要区分，扩展 {@link Empowerment} 增加强度字段。</p>
 */
public final class ElementEmpowerment {

    /**
     * 一条赋能定义：主效果（amplifier 1）+ 副效果（amplifier 0）。
     *
     * @param primary   主效果（体现该元素的核心定位）
     * @param secondary 副效果（可为 null）
     */
    public record Empowerment(MobEffect primary, @Nullable MobEffect secondary) {
    }

    /** 通用赋能：动态/自定义元素未登记时使用 */
    private static final Empowerment GENERIC =
            new Empowerment(MobEffects.DAMAGE_BOOST, MobEffects.MOVEMENT_SPEED);

    private static final Map<Element, Empowerment> TABLE = new HashMap<>();

    static {
        // 光能：烈日=伤害+抗火，电能=移速+伤害，虚空=伤害+吸收盾
        register(Elements.SOLAR, MobEffects.DAMAGE_BOOST, MobEffects.FIRE_RESISTANCE);
        register(Elements.ARC, MobEffects.MOVEMENT_SPEED, MobEffects.DAMAGE_BOOST);
        register(Elements.VOID, MobEffects.DAMAGE_BOOST, MobEffects.ABSORPTION);
        // 暗影：冰影=抗性+冰影护体（自减速），缚丝=移速+伤害，月=夜视+伤害
        register(Elements.STASIS, MobEffects.DAMAGE_RESISTANCE, MobEffects.MOVEMENT_SLOWDOWN);
        register(Elements.STRAND, MobEffects.MOVEMENT_SPEED, MobEffects.DAMAGE_BOOST);
        register(Elements.MOON, MobEffects.NIGHT_VISION, MobEffects.DAMAGE_BOOST);
        // 中性：落星=跳跃+抗性，罡流=移速+缓降，水=水下呼吸+抗性
        register(Elements.SINKSTAR, MobEffects.JUMP, MobEffects.DAMAGE_RESISTANCE);
        register(Elements.MISTFLOW, MobEffects.MOVEMENT_SPEED, MobEffects.SLOW_FALLING);
        register(Elements.TIDE, MobEffects.WATER_BREATHING, MobEffects.DAMAGE_RESISTANCE);
        // 特殊：棱镜=伤害+吸收盾，动能=纯伤害
        register(Elements.PRISM, MobEffects.DAMAGE_BOOST, MobEffects.ABSORPTION);
        register(Elements.KINETIC, MobEffects.DAMAGE_BOOST, null);
    }

    private ElementEmpowerment() {
    }

    /** 注册/覆盖某元素的赋能效果（附属 Mod 可用） */
    public static void register(Element element, MobEffect primary, @Nullable MobEffect secondary) {
        if (element != null && primary != null) {
            TABLE.put(element, new Empowerment(primary, secondary));
        }
    }

    /** 查询某元素的赋能定义（未登记返回通用赋能） */
    public static Empowerment get(@Nullable Element element) {
        return element == null ? GENERIC : TABLE.getOrDefault(element, GENERIC);
    }

    /**
     * 施加元素赋能。
     *
     * @param player   目标玩家
     * @param element  元素
     * @param duration 持续 tick
     */
    public static void apply(@Nullable Player player, @Nullable Element element, int duration) {
        if (player == null || element == null || duration <= 0 || player.level().isClientSide) {
            return;
        }
        Empowerment empowerment = get(element);
        player.addEffect(new MobEffectInstance(empowerment.primary(), duration, 1, false, true));
        if (empowerment.secondary() != null) {
            player.addEffect(new MobEffectInstance(empowerment.secondary(), duration, 0, false, true));
        }
    }

    /** 破盾者赋能（语义化别名，便于调用点自解释） */
    public static void applyShieldBreak(@Nullable Player breaker, @Nullable Element shieldElement, int duration) {
        apply(breaker, shieldElement, duration);
    }

    /** 元素爆发灌注（语义化别名） */
    public static void applyBurst(@Nullable Player player, @Nullable Element element, int duration) {
        apply(player, element, duration);
    }

    /** 当前已登记赋能的元素（调试/文档用） */
    public static List<Element> registeredElements() {
        return List.copyOf(TABLE.keySet());
    }
}
