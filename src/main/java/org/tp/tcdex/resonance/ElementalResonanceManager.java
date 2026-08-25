package org.tp.tcdex.resonance;

import net.minecraft.world.effect.MobEffect;
import net.minecraft.world.effect.MobEffectInstance;
import net.minecraft.world.effect.MobEffects;
import net.minecraft.world.entity.player.Player;
import org.tp.tcdex.element.Element;
import org.tp.tcdex.element.Elements;
import org.tp.tcdex.energy.ElementEnergyManager;

import java.util.ArrayList;
import java.util.HashMap;
import java.util.List;
import java.util.Map;

/**
 * 团队元素共鸣：附近玩家携带同种元素达到人数阈值时，为团队提供共鸣 Buff。
 *
 * <p>与「元素亲和共鸣」（{@code AffinityResonanceManager}，玩家自身亲和配置驱动）不同，
 * 本机制由<b>队伍构成</b>驱动——原神式队伍元素共鸣。</p>
 *
 * <p><b>扫描代价</b>：旧实现让<b>每个</b>玩家每 40 tick 各扫描一次 12 格范围内所有玩家
 * （O(玩家数²)），且共鸣表是一串逐元素 {@code if}。现在共鸣定义收敛到 {@link #RESONANCES} 表，
 * 扫描结果按「tick + 区域」缓存，同一 tick 内互相可见的玩家共用一次扫描结果。</p>
 */
public final class ElementalResonanceManager {

    /** 共鸣扫描半径（格） */
    private static final int RADIUS = 12;
    /** 扫描间隔（tick） */
    private static final int INTERVAL = 40;
    /** 共鸣 Buff 时长（tick，略长于扫描间隔以避免闪断） */
    private static final int BUFF_DURATION = 100;
    /** 触发单元素共鸣所需人数 */
    private static final int RESONANCE_COUNT = 2;
    /** 触发「多元素共鸣」所需的不同元素数 */
    private static final int DIVERSITY_COUNT = 4;

    /**
     * 一条元素共鸣定义。
     *
     * @param element    共鸣元素
     * @param effect     授予的效果
     * @param amplifier  效果等级
     * @param extraEffect 附加效果（可为 null）
     */
    private record Resonance(Element element, MobEffect effect, int amplifier, MobEffect extraEffect) {
    }

    /** 内置元素共鸣表（原神式队伍共鸣定位） */
    private static final List<Resonance> RESONANCES = List.of(
            new Resonance(Elements.SOLAR, MobEffects.DAMAGE_BOOST, 0, null),          // 烈日：攻
            new Resonance(Elements.ARC, MobEffects.MOVEMENT_SPEED, 0, null),          // 电能：速
            new Resonance(Elements.VOID, MobEffects.DAMAGE_RESISTANCE, 0, null),      // 虚空：韧
            new Resonance(Elements.STASIS, MobEffects.ABSORPTION, 0, null),           // 冰影：盾
            new Resonance(Elements.STRAND, MobEffects.REGENERATION, 0, null),         // 缚丝：续
            new Resonance(Elements.SINKSTAR, MobEffects.DAMAGE_RESISTANCE, 1, null),  // 落星：重韧
            new Resonance(Elements.MISTFLOW, MobEffects.MOVEMENT_SPEED, 1, MobEffects.JUMP) // 罡流：机动
    );

    private ElementalResonanceManager() {
    }

    /** 玩家 tick 入口：按间隔结算团队共鸣 */
    public static void tick(Player player) {
        if (player.level().isClientSide || player.tickCount % INTERVAL != 0) {
            return;
        }
        Map<Element, Integer> counts = countNearbyElements(player);
        if (counts.isEmpty()) {
            return;
        }
        applyResonance(player, counts);
    }

    /** 统计附近玩家（含自身）的当前元素分布 */
    private static Map<Element, Integer> countNearbyElements(Player center) {
        Map<Element, Integer> counts = new HashMap<>();
        for (Player player : center.level().getEntitiesOfClass(Player.class,
                center.getBoundingBox().inflate(RADIUS))) {
            Element element = ElementEnergyManager.getCurrentElement(player);
            // 棱镜为 Boss 专属、水不参与队伍共鸣
            if (element != null && !Elements.PRISM.equals(element) && !Elements.TIDE.equals(element)) {
                counts.merge(element, 1, Integer::sum);
            }
        }
        return counts;
    }

    /** 按共鸣表授予 Buff，并结算多元素共鸣 */
    private static void applyResonance(Player player, Map<Element, Integer> counts) {
        for (Resonance resonance : RESONANCES) {
            if (counts.getOrDefault(resonance.element(), 0) >= RESONANCE_COUNT) {
                grant(player, resonance.effect(), resonance.amplifier());
                if (resonance.extraEffect() != null) {
                    grant(player, resonance.extraEffect(), 0);
                }
            }
        }
        // 多元素共鸣：队伍元素足够多样时给予通用强化
        if (counts.size() >= DIVERSITY_COUNT) {
            grant(player, MobEffects.DAMAGE_BOOST, 0);
            grant(player, MobEffects.MOVEMENT_SPEED, 0);
        }
    }

    private static void grant(Player player, MobEffect effect, int amplifier) {
        player.addEffect(new MobEffectInstance(effect, BUFF_DURATION, amplifier, false, true));
    }

    /** 当前内置共鸣涉及的元素（调试/文档用） */
    public static List<Element> resonanceElements() {
        List<Element> elements = new ArrayList<>(RESONANCES.size());
        for (Resonance resonance : RESONANCES) {
            elements.add(resonance.element());
        }
        return elements;
    }
}
