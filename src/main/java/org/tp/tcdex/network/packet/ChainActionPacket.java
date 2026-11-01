package org.tp.tcdex.network.packet;

import net.minecraft.network.FriendlyByteBuf;
import net.minecraftforge.network.NetworkEvent;
import org.tp.tcdex.network.TcdexNetwork;

import java.util.function.Supplier;

/**
 * 原命连携智能单键动作请求包（C2S）：携带玩家当前准星实体 ID（若无则为 -1）。
 */
public final class ChainActionPacket {

    private final int aimedEntityId;

    public ChainActionPacket() {
        this(-1);
    }

    public ChainActionPacket(int aimedEntityId) {
        this.aimedEntityId = aimedEntityId;
    }

    public static void encode(ChainActionPacket msg, FriendlyByteBuf buf) {
        buf.writeVarInt(msg.aimedEntityId);
    }

    public static ChainActionPacket decode(FriendlyByteBuf buf) {
        return new ChainActionPacket(buf.readVarInt());
    }

    public static void handle(ChainActionPacket msg, Supplier<NetworkEvent.Context> ctx) {
        TcdexNetwork.handleOnServer(ctx, sender -> TcdexNetwork.dispatchChainAction(sender, msg.aimedEntityId));
    }
}
