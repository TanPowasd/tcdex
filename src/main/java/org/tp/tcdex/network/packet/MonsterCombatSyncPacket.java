package org.tp.tcdex.network.packet;

import net.minecraft.network.FriendlyByteBuf;
import net.minecraftforge.network.NetworkEvent;
import org.tp.tcdex.api.element.Element;
import org.tp.tcdex.api.element.ElementRegistry;
import org.tp.tcdex.network.TcdexNetwork;
import org.tp.tcdex.state.client.ClientCombatStateCache;

import java.util.HashMap;
import java.util.Map;
import java.util.function.Supplier;

/**
 * 怪物失衡/破绽/元素适应同步包（S2C）。
 */
public final class MonsterCombatSyncPacket {

    private static final int MAX_ID_LENGTH = 128;
    private static final int MAX_ADAPTATIONS = 64;

    private final int entityId;
    private final float imbalance;
    private final int breakTicks;
    private final String breakElement;
    private final Map<Element, Float> adaptations;

    public MonsterCombatSyncPacket(int entityId, float imbalance, int breakTicks,
                                   String breakElement, Map<Element, Float> adaptations) {
        this.entityId = entityId;
        this.imbalance = imbalance;
        this.breakTicks = breakTicks;
        this.breakElement = breakElement == null ? "" : breakElement;
        this.adaptations = adaptations == null ? Map.of() : Map.copyOf(adaptations);
    }

    public static void encode(MonsterCombatSyncPacket msg, FriendlyByteBuf buf) {
        buf.writeVarInt(msg.entityId);
        buf.writeFloat(msg.imbalance);
        buf.writeVarInt(Math.max(0, msg.breakTicks));
        buf.writeUtf(msg.breakElement, MAX_ID_LENGTH);
        buf.writeVarInt(Math.min(msg.adaptations.size(), MAX_ADAPTATIONS));
        int written = 0;
        for (Map.Entry<Element, Float> entry : msg.adaptations.entrySet()) {
            if (written++ >= MAX_ADAPTATIONS) {
                break;
            }
            buf.writeUtf(entry.getKey().id(), MAX_ID_LENGTH);
            buf.writeFloat(entry.getValue());
        }
    }

    public static MonsterCombatSyncPacket decode(FriendlyByteBuf buf) {
        int entityId = buf.readVarInt();
        float imbalance = buf.readFloat();
        int breakTicks = buf.readVarInt();
        String breakElement = buf.readUtf(MAX_ID_LENGTH);
        int count = TcdexNetwork.readBoundedSize(buf.readVarInt(), MAX_ADAPTATIONS);
        Map<Element, Float> adaptations = new HashMap<>(count);
        for (int i = 0; i < count; i++) {
            Element element = ElementRegistry.getElement(buf.readUtf(MAX_ID_LENGTH));
            float value = buf.readFloat();
            if (element != null) {
                adaptations.put(element, value);
            }
        }
        return new MonsterCombatSyncPacket(entityId, imbalance, breakTicks, breakElement, adaptations);
    }

    public static void handle(MonsterCombatSyncPacket msg, Supplier<NetworkEvent.Context> ctx) {
        TcdexNetwork.handleOnClient(ctx, () -> ClientCombatStateCache.syncMonsterCombat(
                msg.entityId, msg.imbalance, msg.breakTicks, msg.breakElement, msg.adaptations));
    }
}
