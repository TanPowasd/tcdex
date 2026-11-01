package org.tp.tcdex.network.packet;

import net.minecraft.network.FriendlyByteBuf;
import net.minecraftforge.network.NetworkEvent;
import org.tp.tcdex.network.TcdexNetwork;
import org.tp.tcdex.state.client.ClientCombatStateCache;

import java.util.function.Supplier;

/**
 * 怪物元素附着同步包（S2C）。
 */
public final class MonsterAuraSyncPacket {

    private static final int MAX_ID_LENGTH = 128;

    private final int entityId;
    private final String elementId;
    private final float aura;

    public MonsterAuraSyncPacket(int entityId, String elementId, float aura) {
        this.entityId = entityId;
        this.elementId = elementId == null ? "" : elementId;
        this.aura = aura;
    }

    public static void encode(MonsterAuraSyncPacket msg, FriendlyByteBuf buf) {
        buf.writeInt(msg.entityId);
        buf.writeUtf(msg.elementId, MAX_ID_LENGTH);
        buf.writeFloat(msg.aura);
    }

    public static MonsterAuraSyncPacket decode(FriendlyByteBuf buf) {
        return new MonsterAuraSyncPacket(buf.readInt(), buf.readUtf(MAX_ID_LENGTH), buf.readFloat());
    }

    public static void handle(MonsterAuraSyncPacket msg, Supplier<NetworkEvent.Context> ctx) {
        TcdexNetwork.handleOnClient(ctx,
                () -> ClientCombatStateCache.syncMonsterAura(msg.entityId, msg.elementId, msg.aura));
    }
}
