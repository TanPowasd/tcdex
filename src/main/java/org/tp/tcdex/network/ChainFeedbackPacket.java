package org.tp.tcdex.network;

import net.minecraft.network.FriendlyByteBuf;
import net.minecraft.network.chat.Component;
import net.minecraftforge.api.distmarker.Dist;
import net.minecraftforge.fml.DistExecutor;
import net.minecraftforge.network.NetworkEvent;
import org.tp.tcdex.hud.ChainTitleHud;

import java.util.function.Supplier;

/**
 * 连携反馈弹字包（服务端 → 客户端）。
 *
 * <p>引爆/终结触发时推送档位名、组合名或终结名，由客户端
 * {@link ChainTitleHud} 以原神式大字弹出渲染。</p>
 */
public class ChainFeedbackPacket {

    /** 档位反馈（连携引爆/元素风暴/原命崩解） */
    public static final int KIND_TIER = 0;
    /** 二元组合专属效果命中（组合名） */
    public static final int KIND_COMBO = 1;
    /** 破绽类型化终结技（终结名） */
    public static final int KIND_FINISHER = 2;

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
        ctx.get().enqueueWork(() ->
                DistExecutor.unsafeRunWhenOn(Dist.CLIENT,
                        () -> () -> ChainTitleHud.push(msg.text, msg.color, msg.kind)));
        ctx.get().setPacketHandled(true);
    }
}
