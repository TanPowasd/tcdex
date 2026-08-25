package org.tp.tcdex.network;

import net.minecraft.network.FriendlyByteBuf;
import net.minecraftforge.network.NetworkEvent;
import org.tp.tcdex.chain.ChainActionType;
import org.tp.tcdex.chain.ChainManager;

import java.util.function.Supplier;

/**
 * 连携按键动作请求包（客户端 → 服务端）。
 *
 * <p>服务端权威：{@link ChainManager#handleAction} 自带请求节流与全部前置条件校验
 * （链是否有效、冷却、目标是否破绽、距离与实体身份），洪泛本包无法获得任何收益。</p>
 */
public class ChainActionPacket {

    private final ChainActionType action;

    public ChainActionPacket() {
        this(ChainActionType.SMART);
    }

    public ChainActionPacket(ChainActionType action) {
        this.action = action == null ? ChainActionType.SMART : action;
    }

    public static void encode(ChainActionPacket msg, FriendlyByteBuf buf) {
        buf.writeEnum(msg.action);
    }

    public static ChainActionPacket decode(FriendlyByteBuf buf) {
        // readEnum 自带范围校验：越界值会抛出而非产生非法枚举
        return new ChainActionPacket(buf.readEnum(ChainActionType.class));
    }

    public static void handle(ChainActionPacket msg, Supplier<NetworkEvent.Context> ctx) {
        PacketHandler.handleOnServer(ctx, sender -> ChainManager.handleAction(sender, msg.action));
    }
}
