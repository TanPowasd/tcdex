package org.tp.tcdex.network.packet;

import net.minecraft.network.FriendlyByteBuf;
import net.minecraftforge.network.NetworkEvent;
import org.tp.tcdex.network.TcdexNetwork;

import java.util.function.Supplier;

/**
 * 元素爆发激活请求包（C2S）。
 */
public final class ElementBurstActivatePacket {

    public static void encode(ElementBurstActivatePacket msg, FriendlyByteBuf buf) {
    }

    public static ElementBurstActivatePacket decode(FriendlyByteBuf buf) {
        return new ElementBurstActivatePacket();
    }

    public static void handle(ElementBurstActivatePacket msg, Supplier<NetworkEvent.Context> ctx) {
        TcdexNetwork.handleOnServer(ctx, TcdexNetwork::dispatchElementBurst);
    }
}
