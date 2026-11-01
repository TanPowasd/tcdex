package org.tp.tcdex.network.packet;

import net.minecraft.network.FriendlyByteBuf;
import net.minecraftforge.network.NetworkEvent;
import org.tp.tcdex.network.TcdexNetwork;

import java.util.function.Supplier;

/**
 * 激活超越请求包（C2S）。
 */
public final class TranscendenceActivatePacket {

    public static void encode(TranscendenceActivatePacket msg, FriendlyByteBuf buf) {
    }

    public static TranscendenceActivatePacket decode(FriendlyByteBuf buf) {
        return new TranscendenceActivatePacket();
    }

    public static void handle(TranscendenceActivatePacket msg, Supplier<NetworkEvent.Context> ctx) {
        TcdexNetwork.handleOnServer(ctx, TcdexNetwork::dispatchTranscendence);
    }
}
