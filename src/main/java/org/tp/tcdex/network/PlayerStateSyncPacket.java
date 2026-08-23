package org.tp.tcdex.network;

import net.minecraft.network.FriendlyByteBuf;
import net.minecraftforge.network.NetworkEvent;
import org.tp.tcdex.element.Element;
import org.tp.tcdex.hud.ElementEnergyHud;
import org.tp.tcdex.hud.TcdexBuffHud;
import org.tp.tcdex.modifier.elemental.ElementStatus;
import org.tp.tcdex.shield.PlayerShieldHud;

import java.util.Map;
import java.util.function.Supplier;
import java.util.HashMap;
import org.tp.tcdex.element.ElementManager;

/**
 * 玩家状态同步包（服务端 → 客户端，HUD 显示用）：
 * 护盾值、急切刀锋 buff/冷却、万般皆允形态状态、超越光暗能量槽、玩家元素状态。
 * 服务端权威收集（玩家/工具 NBT），客户端仅渲染。
 */
public class PlayerStateSyncPacket {

    private final float shield;
    private final float maxShield;
    private final int eagerBuffTicks;
    private final int eagerCooldownTicks;
    private final byte apMode;        // 0=无 1=虚 2=允
    private final float apForbidden;
    private final int apSinTicks;
    private final int apCombo;
    private final int devourTicks;
    private final float transLight;   // 超越：光之能量（0-100）
    private final float transDark;    // 超越：暗之能量（0-100）
    private final int transActiveTicks; // 超越：激活剩余 tick
    private final float elementEnergy; // 元素能量（0-100）
    private final float elementMaxEnergy;
    private final float rechargeEfficiency;
    private final String burstElementId;  // 当前爆发元素 id，空串=无
    private final Map<Element, ElementStatus> elementStates;
    private final java.util.List<String> resonanceNames;

    public PlayerStateSyncPacket(float shield, float maxShield,
                                 int eagerBuffTicks, int eagerCooldownTicks,
                                 byte apMode, float apForbidden, int apSinTicks, int apCombo,
                                 int devourTicks,
                                 float transLight, float transDark, int transActiveTicks,
                                 float elementEnergy, float elementMaxEnergy, float rechargeEfficiency, String burstElementId,
                                 Map<Element, ElementStatus> elementStates,
                                 java.util.List<String> resonanceNames) {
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
        this.burstElementId = burstElementId;
        this.elementStates = elementStates;
        this.resonanceNames = resonanceNames == null ? java.util.List.of() : java.util.List.copyOf(resonanceNames);
    }

    public static void encode(PlayerStateSyncPacket msg, FriendlyByteBuf buf) {
        buf.writeFloat(msg.shield);
        buf.writeFloat(msg.maxShield);
        buf.writeInt(msg.eagerBuffTicks);
        buf.writeInt(msg.eagerCooldownTicks);
        buf.writeByte(msg.apMode);
        buf.writeFloat(msg.apForbidden);
        buf.writeInt(msg.apSinTicks);
        buf.writeInt(msg.apCombo);
        buf.writeInt(msg.devourTicks);
        buf.writeFloat(msg.transLight);
        buf.writeFloat(msg.transDark);
        buf.writeInt(msg.transActiveTicks);
        buf.writeFloat(msg.elementEnergy);
        buf.writeFloat(msg.elementMaxEnergy);
        buf.writeFloat(msg.rechargeEfficiency);
        buf.writeUtf(msg.burstElementId);
        buf.writeByte(msg.elementStates.size());
        for (Map.Entry<Element, ElementStatus> entry : msg.elementStates.entrySet()) {
            buf.writeUtf(entry.getKey().getId());
            buf.writeFloat(entry.getValue().stacks);
            buf.writeInt(entry.getValue().duration);
        }
        buf.writeByte(msg.resonanceNames.size());
        for (String name : msg.resonanceNames) {
            buf.writeUtf(name);
        }
    }

    public static PlayerStateSyncPacket decode(FriendlyByteBuf buf) {
        float shield = buf.readFloat();
        float maxShield = buf.readFloat();
        int eagerBuffTicks = buf.readInt();
        int eagerCooldownTicks = buf.readInt();
        byte apMode = buf.readByte();
        float apForbidden = buf.readFloat();
        int apSinTicks = buf.readInt();
        int apCombo = buf.readInt();
        int devourTicks = buf.readInt();
        float transLight = buf.readFloat();
        float transDark = buf.readFloat();
        int transActiveTicks = buf.readInt();
        float elementEnergy = buf.readFloat();
        float elementMaxEnergy = buf.readFloat();
        float rechargeEfficiency = buf.readFloat();
        String burstElementId = buf.readUtf();
        Map<Element, ElementStatus> states = new HashMap<>();
        int count = buf.readByte();
        for (int i = 0; i < count; i++) {
            Element element = ElementManager.parseElement(buf.readUtf());
            float stacks = buf.readFloat();
            int duration = buf.readInt();
            if (element != null) {
                states.put(element, new ElementStatus(stacks, duration));
            }
        }
        java.util.List<String> resonances = new java.util.ArrayList<>();
        int resonanceCount = buf.readByte();
        for (int i = 0; i < resonanceCount; i++) {
            resonances.add(buf.readUtf());
        }
        return new PlayerStateSyncPacket(shield, maxShield, eagerBuffTicks, eagerCooldownTicks,
                apMode, apForbidden, apSinTicks, apCombo, devourTicks,
                transLight, transDark, transActiveTicks,
                elementEnergy, elementMaxEnergy, rechargeEfficiency, burstElementId,
                states, resonances);
    }

    public static void handle(PlayerStateSyncPacket msg, Supplier<NetworkEvent.Context> ctx) {
        ctx.get().enqueueWork(() -> {
            PlayerShieldHud.sync(msg.shield, msg.maxShield);
            TcdexBuffHud.syncAll(msg.eagerBuffTicks, msg.eagerCooldownTicks,
                    msg.apMode, msg.apForbidden, msg.apSinTicks, msg.apCombo,
                    msg.devourTicks,
                    msg.transLight, msg.transDark, msg.transActiveTicks,
                    msg.elementStates);
            TcdexBuffHud.syncResonances(msg.resonanceNames);
            ElementEnergyHud.sync(msg.elementEnergy, msg.elementMaxEnergy,
                    msg.rechargeEfficiency, org.tp.tcdex.element.ElementManager.parseElement(msg.burstElementId));
        });
        ctx.get().setPacketHandled(true);
    }
}
