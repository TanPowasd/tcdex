package org.tp.tcdex.network.packet;

import net.minecraft.network.FriendlyByteBuf;
import net.minecraftforge.network.NetworkEvent;
import org.tp.tcdex.network.TcdexNetwork;
import org.tp.tcdex.state.client.ClientCombatStateCache;

import java.util.function.Supplier;

/**
 * 怪物护盾同步包（S2C）。
 */
public final class MonsterShieldSyncPacket {

    private static final int MAX_ID_LENGTH = 128;

    private final int entityId;
    private final String elementId;
    private final float amount;

    public MonsterShieldSyncPacket(int entityId, String elementId, float amount) {
        this.entityId = entityId;
        this.elementId = elementId == null ? "" : elementId;
        this.amount = amount;
    }

    public static void encode(MonsterShieldSyncPacket msg, FriendlyByteBuf buf) {
        buf.writeInt(msg.entityId);
        buf.writeUtf(msg.elementId, MAX_ID_LENGTH);
        buf.writeFloat(msg.amount);
    }

    public static MonsterShieldSyncPacket decode(FriendlyByteBuf buf) {
        return new MonsterShieldSyncPacket(buf.readInt(), buf.readUtf(MAX_ID_LENGTH), buf.readFloat());
    }

    public static void handle(MonsterShieldSyncPacket msg, Supplier<NetworkEvent.Context> ctx) {
        TcdexNetwork.handleOnClient(ctx,
                () -> ClientCombatStateCache.syncMonsterShield(msg.entityId, msg.elementId, msg.amount));
    }
}
