package org.tp.tcdex.network;

import net.minecraft.network.FriendlyByteBuf;
import net.minecraftforge.network.NetworkEvent;
import org.tp.tcdex.transcendence.TranscendenceManager;

import java.util.function.Supplier;

/**
 * 激活超越请求包（客户端 → 服务端，按键触发）。
 *
 * <p>服务端权威：{@link TranscendenceManager#tryActivate} 自行校验「双槽已满且未激活」，
 * 客户端只能请求、不能决定结果。</p>
 */
public class TranscendenceActivatePacket {

    public TranscendenceActivatePacket() {
    }

    public static void encode(TranscendenceActivatePacket msg, FriendlyByteBuf buf) {
    }

    public static TranscendenceActivatePacket decode(FriendlyByteBuf buf) {
        return new TranscendenceActivatePacket();
    }

    public static void handle(TranscendenceActivatePacket msg, Supplier<NetworkEvent.Context> ctx) {
        PacketHandler.handleOnServer(ctx,
                sender -> TranscendenceManager.tryActivate(sender, sender.level().getGameTime()));
    }
}
