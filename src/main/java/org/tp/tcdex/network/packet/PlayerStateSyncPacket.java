package org.tp.tcdex.network.packet;

import net.minecraft.network.FriendlyByteBuf;
import net.minecraftforge.network.NetworkEvent;
import org.tp.tcdex.api.element.Element;
import org.tp.tcdex.api.element.ElementRegistry;
import org.tp.tcdex.network.TcdexNetwork;
import org.tp.tcdex.state.client.ClientCombatStateCache;
import org.tp.tcdex.state.entity.ElementStatus;

import java.util.ArrayList;
import java.util.HashMap;
import java.util.List;
import java.util.Map;
import java.util.function.Supplier;

/**
 * 玩家状态同步包（S2C）：护盾、急切刀锋、万般皆允、吞噬、超越、元素能量、自身元素状态与共鸣列表。
 */
public final class PlayerStateSyncPacket {

    private static final int MAX_ELEMENT_STATES = 64;
    private static final int MAX_RESONANCES = 32;
    private static final int MAX_ID_LENGTH = 128;
    private static final int MAX_NAME_LENGTH = 128;

    private final float shield;
    private final float maxShield;
    private final int eagerBuffTicks;
    private final int eagerCooldownTicks;
    private final byte apMode;
    private final float apForbidden;
    private final int apSinTicks;
    private final int apCombo;
    private final int devourTicks;
    private final float transLight;
    private final float transDark;
    private final int transActiveTicks;
    private final float elementEnergy;
    private final float elementMaxEnergy;
    private final float rechargeEfficiency;
    private final String burstElementId;
    private final Map<Element, ElementStatus> elementStates;
    private final List<String> resonanceNames;

    public PlayerStateSyncPacket(
            float shield, float maxShield,
            int eagerBuffTicks, int eagerCooldownTicks,
            byte apMode, float apForbidden, int apSinTicks, int apCombo,
            int devourTicks,
            float transLight, float transDark, int transActiveTicks,
            float elementEnergy, float elementMaxEnergy, float rechargeEfficiency,
            String burstElementId,
            Map<Element, ElementStatus> elementStates,
            List<String> resonanceNames
    ) {
        this.shield = shield;
        this.maxShield = maxShield;
        this.eagerBuffTicks = eagerBuffTicks;
        this.eagerCooldownTicks = eagerCooldownTicks;
        this.apMode = apMode;
        this.apForbidden = apForbidden;
        this.apSinTicks = apSinTicks;
        this.apCombo = apCombo;
        this.devourTicks = devourTicks;
        this.transLight = transLight;
        this.transDark = transDark;
        this.transActiveTicks = transActiveTicks;
        this.elementEnergy = elementEnergy;
        this.elementMaxEnergy = elementMaxEnergy;
        this.rechargeEfficiency = rechargeEfficiency;
        this.burstElementId = burstElementId == null ? "" : burstElementId;
        this.elementStates = elementStates == null ? Map.of() : Map.copyOf(elementStates);
        this.resonanceNames = resonanceNames == null ? List.of() : List.copyOf(resonanceNames);
    }

    public static void encode(PlayerStateSyncPacket msg, FriendlyByteBuf buf) {
        buf.writeFloat(msg.shield);
        buf.writeFloat(msg.maxShield);
        buf.writeVarInt(Math.max(0, msg.eagerBuffTicks));
        buf.writeVarInt(Math.max(0, msg.eagerCooldownTicks));
        buf.writeByte(msg.apMode);
        buf.writeFloat(msg.apForbidden);
        buf.writeVarInt(Math.max(0, msg.apSinTicks));
        buf.writeVarInt(Math.max(0, msg.apCombo));
        buf.writeVarInt(Math.max(0, msg.devourTicks));
        buf.writeFloat(msg.transLight);
        buf.writeFloat(msg.transDark);
        buf.writeVarInt(Math.max(0, msg.transActiveTicks));
        buf.writeFloat(msg.elementEnergy);
        buf.writeFloat(msg.elementMaxEnergy);
        buf.writeFloat(msg.rechargeEfficiency);
        buf.writeUtf(msg.burstElementId, MAX_ID_LENGTH);

        buf.writeVarInt(Math.min(msg.elementStates.size(), MAX_ELEMENT_STATES));
        int written = 0;
        for (Map.Entry<Element, ElementStatus> entry : msg.elementStates.entrySet()) {
            if (written++ >= MAX_ELEMENT_STATES) {
                break;
            }
            buf.writeUtf(entry.getKey().id(), MAX_ID_LENGTH);
            buf.writeFloat(entry.getValue().stacks());
            buf.writeVarInt(Math.max(0, entry.getValue().duration()));
        }

        buf.writeVarInt(Math.min(msg.resonanceNames.size(), MAX_RESONANCES));
        int resWritten = 0;
        for (String name : msg.resonanceNames) {
            if (resWritten++ >= MAX_RESONANCES) {
                break;
            }
            buf.writeUtf(name, MAX_NAME_LENGTH);
        }
    }

    public static PlayerStateSyncPacket decode(FriendlyByteBuf buf) {
        float shield = buf.readFloat();
        float maxShield = buf.readFloat();
        int eagerBuffTicks = buf.readVarInt();
        int eagerCooldownTicks = buf.readVarInt();
        byte apMode = buf.readByte();
        float apForbidden = buf.readFloat();
        int apSinTicks = buf.readVarInt();
        int apCombo = buf.readVarInt();
        int devourTicks = buf.readVarInt();
        float transLight = buf.readFloat();
        float transDark = buf.readFloat();
        int transActiveTicks = buf.readVarInt();
        float elementEnergy = buf.readFloat();
        float elementMaxEnergy = buf.readFloat();
        float rechargeEfficiency = buf.readFloat();
        String burstElementId = buf.readUtf(MAX_ID_LENGTH);

        int count = TcdexNetwork.readBoundedSize(buf.readVarInt(), MAX_ELEMENT_STATES);
        Map<Element, ElementStatus> states = new HashMap<>(count);
        for (int i = 0; i < count; i++) {
            Element element = ElementRegistry.getElement(buf.readUtf(MAX_ID_LENGTH));
            float stacks = buf.readFloat();
            int duration = buf.readVarInt();
            if (element != null) {
                states.put(element, new ElementStatus(stacks, duration));
            }
        }

        int resonanceCount = TcdexNetwork.readBoundedSize(buf.readVarInt(), MAX_RESONANCES);
        List<String> resonances = new ArrayList<>(resonanceCount);
        for (int i = 0; i < resonanceCount; i++) {
            resonances.add(buf.readUtf(MAX_NAME_LENGTH));
        }

        return new PlayerStateSyncPacket(
                shield, maxShield,
                eagerBuffTicks, eagerCooldownTicks,
                apMode, apForbidden, apSinTicks, apCombo,
                devourTicks,
                transLight, transDark, transActiveTicks,
                elementEnergy, elementMaxEnergy, rechargeEfficiency,
                burstElementId, states, resonances
        );
    }

    public static void handle(PlayerStateSyncPacket msg, Supplier<NetworkEvent.Context> ctx) {
        TcdexNetwork.handleOnClient(ctx, () -> ClientCombatStateCache.syncPlayerState(
                msg.shield, msg.maxShield,
                msg.eagerBuffTicks, msg.eagerCooldownTicks,
                msg.apMode, msg.apForbidden, msg.apSinTicks, msg.apCombo,
                msg.devourTicks,
                msg.transLight, msg.transDark, msg.transActiveTicks,
                msg.elementEnergy, msg.elementMaxEnergy, msg.rechargeEfficiency,
                ElementRegistry.getElement(msg.burstElementId),
                msg.elementStates, msg.resonanceNames
        ));
    }
}
