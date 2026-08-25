package org.tp.tcdex.network;

import net.minecraft.network.FriendlyByteBuf;
import net.minecraftforge.network.NetworkEvent;
import org.tp.tcdex.energy.ElementEnergyManager;

import java.util.function.Supplier;

/**
 * 元素爆发激活请求包（客户端 → 服务端，按键触发）。
 *
 * <p>服务端权威：{@link ElementEnergyManager#tryActivateBurst} 自行校验能量与冷却，
 * 洪泛该包无法绕过任何条件。</p>
 */
public class ElementBurstActivatePacket {

    public ElementBurstActivatePacket() {
    }

    public static void encode(ElementBurstActivatePacket msg, FriendlyByteBuf buf) {
    }

    public static ElementBurstActivatePacket decode(FriendlyByteBuf buf) {
        return new ElementBurstActivatePacket();
    }

    public static void handle(ElementBurstActivatePacket msg, Supplier<NetworkEvent.Context> ctx) {
        PacketHandler.handleOnServer(ctx,
                sender -> ElementEnergyManager.tryActivateBurst(sender, sender.level().getGameTime()));
    }
}
