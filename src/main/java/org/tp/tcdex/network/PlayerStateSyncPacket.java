package org.tp.tcdex.network;

import net.minecraft.network.FriendlyByteBuf;
import net.minecraftforge.network.NetworkEvent;
import org.tp.tcdex.element.Element;
import org.tp.tcdex.element.ElementManager;
import org.tp.tcdex.hud.ElementEnergyHud;
import org.tp.tcdex.hud.TcdexBuffHud;
import org.tp.tcdex.modifier.elemental.ElementStatus;
import org.tp.tcdex.shield.PlayerShieldHud;

import java.util.ArrayList;
import java.util.HashMap;
import java.util.List;
import java.util.Map;
import java.util.function.Supplier;

/**
 * 玩家状态同步包（服务端 → 客户端，HUD 显示用）：
 * 护盾值、急切刀锋 buff/冷却、万般皆允形态状态、超越光暗能量槽、玩家元素状态、元素共鸣。
 * 服务端权威收集（玩家/工具 NBT），客户端仅渲染。
 *
 * <p>集合长度使用 varInt 且解码时受上限约束——旧实现用 {@code writeByte(size)}，
 * 一旦附属 mod 注册超过 255 个元素就会静默截断/错位整条流。</p>
 */
public class PlayerStateSyncPacket {

    /** 元素状态最大条目数 */
    private static final int MAX_ELEMENT_STATES = 64;
    /** 共鸣名最大条目数 */
    private static final int MAX_RESONANCES = 32;
    /** 元素 id / 共鸣名最大长度 */
    private static final int MAX_ID_LENGTH = 128;
    private static final int MAX_NAME_LENGTH = 128;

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
    private final List<String> resonanceNames;

    public PlayerStateSyncPacket(float shield, float maxShield,
                                 int eagerBuffTicks, int eagerCooldownTicks,
                                 byte apMode, float apForbidden, int apSinTicks, int apCombo,
                                 int devourTicks,
                                 float transLight, float transDark, int transActiveTicks,
                                 float elementEnergy, float elementMaxEnergy, float rechargeEfficiency,
                                 String burstElementId,
                                 Map<Element, ElementStatus> elementStates,
                                 List<String> resonanceNames) {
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
            buf.writeUtf(entry.getKey().getId(), MAX_ID_LENGTH);
            buf.writeFloat(entry.getValue().stacks);
            buf.writeVarInt(Math.max(0, entry.getValue().duration));
        }
        buf.writeVarInt(Math.min(msg.resonanceNames.size(), MAX_RESONANCES));
        int resonanceWritten = 0;
        for (String name : msg.resonanceNames) {
            if (resonanceWritten++ >= MAX_RESONANCES) {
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

        Map<Element, ElementStatus> states = new HashMap<>();
        int count = PacketHandler.readBoundedSize(buf.readVarInt(), MAX_ELEMENT_STATES);
        for (int i = 0; i < count; i++) {
            Element element = ElementManager.parseElement(buf.readUtf(MAX_ID_LENGTH));
            float stacks = buf.readFloat();
            int duration = buf.readVarInt();
            if (element != null) {
                states.put(element, new ElementStatus(stacks, duration));
            }
        }

        int resonanceCount = PacketHandler.readBoundedSize(buf.readVarInt(), MAX_RESONANCES);
        List<String> resonances = new ArrayList<>(resonanceCount);
        for (int i = 0; i < resonanceCount; i++) {
            resonances.add(buf.readUtf(MAX_NAME_LENGTH));
        }

        return new PlayerStateSyncPacket(shield, maxShield, eagerBuffTicks, eagerCooldownTicks,
                apMode, apForbidden, apSinTicks, apCombo, devourTicks,
                transLight, transDark, transActiveTicks,
                elementEnergy, elementMaxEnergy, rechargeEfficiency, burstElementId,
                states, resonances);
    }

    public static void handle(PlayerStateSyncPacket msg, Supplier<NetworkEvent.Context> ctx) {
        PacketHandler.handleOnClient(ctx, () -> {
            PlayerShieldHud.sync(msg.shield, msg.maxShield);
            TcdexBuffHud.syncAll(msg.eagerBuffTicks, msg.eagerCooldownTicks,
                    msg.apMode, msg.apForbidden, msg.apSinTicks, msg.apCombo,
                    msg.devourTicks,
                    msg.transLight, msg.transDark, msg.transActiveTicks,
                    msg.elementStates);
            TcdexBuffHud.syncResonances(msg.resonanceNames);
            ElementEnergyHud.sync(msg.elementEnergy, msg.elementMaxEnergy,
                    msg.rechargeEfficiency, ElementManager.parseElement(msg.burstElementId));
        });
    }
}
