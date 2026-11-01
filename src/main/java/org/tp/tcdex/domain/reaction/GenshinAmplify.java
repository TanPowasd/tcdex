package org.tp.tcdex.domain.reaction;

import net.minecraft.network.chat.Component;
import net.minecraft.network.chat.TextColor;
import net.minecraft.world.entity.LivingEntity;
import net.minecraft.world.entity.player.Player;
import net.minecraftforge.network.PacketDistributor;
import org.tp.tcdex.api.element.Element;
import org.tp.tcdex.api.element.Elements;
import org.tp.tcdex.core.config.ConfigSnapshot;
import org.tp.tcdex.core.debug.TcdexDebug;
import org.tp.tcdex.network.TcdexNetwork;
import org.tp.tcdex.network.packet.WorldFloatingTextPacket;
import org.tp.tcdex.state.entity.ElementStatus;
import org.tp.tcdex.state.entity.ElementalEntityAccess;
import org.tp.tcdex.state.entity.EntityElementalComponent;

import javax.annotation.Nullable;
import java.util.List;
import java.util.Locale;

/**
 * 原神式一手元素攻击增幅（蒸发 / 融化正逆克制乘区）。
 */
public final class GenshinAmplify {

    private static final float POSITIVE_MULTIPLIER = 2.0f;
    private static final float NEGATIVE_MULTIPLIER = 1.5f;
    private static final float AURA_THRESHOLD = 2.0f;
    private static final float CONSUME_AMOUNT = 0.5f;

    private record AmplifyPair(Element aura, Element trigger, boolean positive, String langKey) {}

    private static final List<AmplifyPair> PAIRS = List.of(
            new AmplifyPair(Elements.SOLAR, Elements.TIDE, true, "vaporize"),
            new AmplifyPair(Elements.TIDE, Elements.SOLAR, false, "vaporize"),
            new AmplifyPair(Elements.STASIS, Elements.SOLAR, true, "melt"),
            new AmplifyPair(Elements.SOLAR, Elements.STASIS, false, "melt")
    );

    private GenshinAmplify() {
    }

    public static float tryAmplify(LivingEntity target, @Nullable Element attackElement, @Nullable LivingEntity source) {
        if (target == null || attackElement == null
                || !ConfigSnapshot.get().elements().reactionsEnabled()
                || target.level().isClientSide) {
            return 1.0f;
        }
        EntityElementalComponent comp = ElementalEntityAccess.of(target);
        for (AmplifyPair pair : PAIRS) {
            if (!pair.trigger().equals(attackElement)) {
                continue;
            }
            ElementStatus status = comp.getStatus(pair.aura());
            if (status == null || status.aura() < AURA_THRESHOLD) {
                return 1.0f;
            }
            comp.consumeAura(pair.aura(), CONSUME_AMOUNT);
            showFeedback(target, pair);
            debug(source, target, pair);
            return pair.positive() ? POSITIVE_MULTIPLIER : NEGATIVE_MULTIPLIER;
        }
        return 1.0f;
    }

    private static void showFeedback(LivingEntity target, AmplifyPair pair) {
        if (target.level().isClientSide) {
            return;
        }
        Component text = Component.translatable("reaction.tcdex.genshin_amplify." + pair.langKey())
                .withStyle(style -> style.withColor(TextColor.fromRgb(pair.trigger().color())));
        TcdexNetwork.sendToNear(
                new PacketDistributor.TargetPoint(target.getX(), target.getY() + 1.6, target.getZ(), 64.0, target.level().dimension()),
                new WorldFloatingTextPacket(target.level().dimension(), target.getX(), target.getY() + 1.6, target.getZ(), text)
        );
    }

    private static void debug(@Nullable LivingEntity source, LivingEntity target, AmplifyPair pair) {
        if (!TcdexDebug.isReactionDebugEnabled()) {
            return;
        }
        String message = String.format(Locale.ROOT, "[TCDEX反应] %s+%s -> 增幅(%s ×%.2f) | 目标: %s",
                pair.aura().id(), pair.trigger().id(), pair.langKey(),
                pair.positive() ? POSITIVE_MULTIPLIER : NEGATIVE_MULTIPLIER,
                target.getDisplayName().getString());
        if (source instanceof Player player) {
            player.sendSystemMessage(Component.literal(message));
        } else if (target instanceof Player player) {
            player.sendSystemMessage(Component.literal(message));
        }
    }
}
