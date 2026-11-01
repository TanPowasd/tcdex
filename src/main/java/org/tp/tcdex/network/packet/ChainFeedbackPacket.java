package org.tp.tcdex.network.packet;

import net.minecraft.network.FriendlyByteBuf;
import net.minecraft.network.chat.Component;
import net.minecraftforge.network.NetworkEvent;
import org.tp.tcdex.network.TcdexNetwork;
import org.tp.tcdex.state.client.ClientCombatStateCache;

import java.util.function.Supplier;

/**
 * 连携反馈弹字包（S2C）：推送和弦奏鸣、签名曲目、破绽终结技或接力变奏标题。
 */
public final class ChainFeedbackPacket {

    public static final int KIND_CHORD = 0;
    public static final int KIND_SIGNATURE = 1;
    public static final int KIND_FINISHER = 2;
    public static final int KIND_VARIATION = 3;

    private final Component text;
    private final int color;
    private final int kind;

    public ChainFeedbackPacket(Component text, int color, int kind) {
        this.text = text;
        this.color = color;
        this.kind = kind;
    }

    public static void encode(ChainFeedbackPacket msg, FriendlyByteBuf buf) {
        buf.writeComponent(msg.text);
        buf.writeInt(msg.color);
        buf.writeByte(msg.kind);
    }

    public static ChainFeedbackPacket decode(FriendlyByteBuf buf) {
        return new ChainFeedbackPacket(buf.readComponent(), buf.readInt(), buf.readByte());
    }

    public static void handle(ChainFeedbackPacket msg, Supplier<NetworkEvent.Context> ctx) {
        TcdexNetwork.handleOnClient(ctx,
                () -> ClientCombatStateCache.pushChainTitle(msg.text, msg.color, msg.kind));
    }
}
