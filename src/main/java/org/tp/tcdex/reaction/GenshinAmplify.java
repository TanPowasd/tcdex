package org.tp.tcdex.reaction;

import net.minecraft.network.chat.Component;
import net.minecraft.network.chat.TextColor;
import net.minecraft.world.entity.LivingEntity;
import net.minecraft.world.entity.player.Player;
import net.minecraftforge.network.PacketDistributor;
import org.tp.tcdex.debug.TcdexDebug;
import org.tp.tcdex.element.Element;
import org.tp.tcdex.modifier.elemental.ElementStatus;
import org.tp.tcdex.modifier.elemental.IElementalEntity;
import org.tp.tcdex.network.PacketHandler;
import org.tp.tcdex.network.WorldFloatingTextPacket;

import javax.annotation.Nullable;
import java.util.List;
import java.util.Locale;

/**
 * 原神式增幅反应（共存式·温和版）：对齐原神「蒸发 / 融化」语义——
 * 攻击者的元素命中目标身上「被克制方向」的既有主附着时，<b>放大本次攻击伤害</b>，
 * 而不是像 {@code AmplifyReactionModule} 那样给攻击者上一个后续生效的力量 buff。
 *
 * <p><b>为什么不在反应引擎里做</b>：{@code ElementReactionEngine.executeReaction}
 * 在命中<b>之后</b>结算，拿不到触发这一击的伤害数值；真正的增幅必须在
 * {@link org.tp.tcdex.event.ElementalDamageEvents#onLivingHurt} 的普攻结算链中、
 * 于最终数额定稿前乘算。</p>
 *
 * <p><b>共存策略</b>（用户决策）：增幅不标记元素对冷却、消耗少量附着，
 * 目标残留的附着仍可供注册表中同名 DAMAGE 反应（如蒸发直伤 14）正常触发——
 * 双机制按附着资源自然分流，手感更丰富但不如纯转化版贴原神。
 * 增幅 proc 需要 ≥{@link #AURA_THRESHOLD} 的主附着并消耗 {@link #CONSUME_AMOUNT}，
 * 因此天然有频率上限，无需额外冷却表（新增世界级静态表须登记清理时机，能省则省）。</p>
 *
 * <p><b>正逆克制口径</b>（biligame wiki 元素反应页，2026-08 核对现行版本）：
 * 正克制 ×2.0（水打烈日附着、烈日打冰影附着）；逆克制 ×1.5（反之）。
 * 元素精通/匠魂词条缩放留二期接入，避免首轮改动引入双重计数面。</p>
 */
public final class GenshinAmplify {

    /** 正克制倍率 */
    private static final float POSITIVE_MULTIPLIER = 2.0f;
    /** 逆克制倍率 */
    private static final float NEGATIVE_MULTIPLIER = 1.5f;
    /** 触发增幅所需的主附着量下限 */
    private static final float AURA_THRESHOLD = 2.0f;
    /** 每次增幅消耗的主附着量（留余量给 DAMAGE 反应，实现共存） */
    private static final float CONSUME_AMOUNT = 0.5f;

    /** 内置增幅方向对：aura=目标已有主附着，trigger=攻击元素 */
    private record AmplifyPair(Element aura, Element trigger, boolean positive, String langKey) {
    }

    private static final List<AmplifyPair> PAIRS = List.of(
            // 水 打 火附着：蒸发·正克
            new AmplifyPair(org.tp.tcdex.element.Elements.SOLAR, org.tp.tcdex.element.Elements.TIDE, true, "vaporize"),
            // 火 打 水附着：蒸发·逆克
            new AmplifyPair(org.tp.tcdex.element.Elements.TIDE, org.tp.tcdex.element.Elements.SOLAR, false, "vaporize"),
            // 火 打 冰附着：融化·正克
            new AmplifyPair(org.tp.tcdex.element.Elements.STASIS, org.tp.tcdex.element.Elements.SOLAR, true, "melt"),
            // 冰 打 火附着：融化·逆克
            new AmplifyPair(org.tp.tcdex.element.Elements.SOLAR, org.tp.tcdex.element.Elements.STASIS, false, "melt"));

    private GenshinAmplify() {
    }

    /**
     * 尝试为一次一手元素攻击施加原神式增幅。
     *
     * @param target        受击目标（读取其元素附着）
     * @param attackElement 本次攻击解析出的元素
     * @param source        攻击者（仅用于调试输出）
     * @return 伤害乘数；不满足条件恒为 1.0
     */
    public static float tryAmplify(LivingEntity target, Element attackElement, @Nullable LivingEntity source) {
        if (target == null || attackElement == null
                || !ElementReactionEngine.isEnabled() || target.level().isClientSide) {
            return 1.0f;
        }
        IElementalEntity data = IElementalEntity.of(target);
        for (AmplifyPair pair : PAIRS) {
            if (!pair.trigger().equals(attackElement)) {
                continue;
            }
            ElementStatus status = data.getAllElementStates().get(pair.aura());
            if (status == null || status.aura < AURA_THRESHOLD) {
                return 1.0f;
            }
            data.consumeAura(pair.aura(), CONSUME_AMOUNT);
            showFeedback(target, pair);
            debug(source, target, pair);
            return pair.positive() ? POSITIVE_MULTIPLIER : NEGATIVE_MULTIPLIER;
        }
        return 1.0f;
    }

    /** 目标头顶弹出增幅弹字（复用反应符号的世界空间通道） */
    private static void showFeedback(LivingEntity target, AmplifyPair pair) {
        if (target.level().isClientSide) {
            return;
        }
        Component text = Component.translatable("reaction.tcdex.genshin_amplify." + pair.langKey())
                .withStyle(style -> style.withColor(TextColor.fromRgb(pair.trigger().getColor())));
        PacketHandler.CHANNEL.send(PacketDistributor.NEAR.with(() ->
                        new PacketDistributor.TargetPoint(
                                target.getX(), target.getY() + 1.6, target.getZ(),
                                64 * 64, target.level().dimension())),
                new WorldFloatingTextPacket(target.level().dimension(),
                        target.getX(), target.getY() + 1.6, target.getZ(), text));
    }

    private static void debug(@Nullable LivingEntity source, LivingEntity target, AmplifyPair pair) {
        if (!TcdexDebug.isReactionDebugEnabled()) {
            return;
        }
        String message = String.format(Locale.ROOT, "[TCDEX反应] %s+%s -> 增幅(%s ×%.2f) | 目标: %s",
                pair.aura().getId(), pair.trigger().getId(),
                pair.langKey(),
                pair.positive() ? POSITIVE_MULTIPLIER : NEGATIVE_MULTIPLIER,
                target.getDisplayName().getString());
        if (source instanceof Player player) {
            player.sendSystemMessage(Component.literal(message));
        } else if (target instanceof Player player) {
            player.sendSystemMessage(Component.literal(message));
        }
    }
}
