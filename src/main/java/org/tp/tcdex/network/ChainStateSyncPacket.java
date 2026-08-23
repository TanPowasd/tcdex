package org.tp.tcdex.network;

import net.minecraft.network.FriendlyByteBuf;
import net.minecraftforge.network.NetworkEvent;
import org.tp.tcdex.chain.ChainEntry;
import org.tp.tcdex.chain.MomentumPhase;
import org.tp.tcdex.hud.ChainHud;
import org.tp.tcdex.element.Element;

import java.util.ArrayList;
import java.util.List;
import java.util.function.Supplier;
import org.tp.tcdex.element.ElementManager;

/**
 * 连携状态同步包（服务端 → 客户端，HUD 显示用）。
 *
 * <p>v2 新增：时机阶段/倍率、档位、升格就绪标记（旧构造器保留，缺省为中性值）。</p>
 */
public class ChainStateSyncPacket {

    private final List<ChainEntry> mainChain;
    private final List<ChainEntry> focusChain;
    private final float groupOverflow;
    private final int detonateCooldown;
    private final int chainBuffTicks;
    /** 时机阶段 ordinal（MomentumPhase；0=GROWTH 1=MATURITY 2=DECLINE） */
    private final byte momentumPhase;
    /** 当前时机倍率 */
    private final float momentumMultiplier;
    /** 连携档位（0–3） */
    private final byte tier;
    /** 群体溢出是否满槽（升格就绪） */
    private final boolean overflowCharged;

    public ChainStateSyncPacket(List<ChainEntry> mainChain, List<ChainEntry> focusChain,
                                float groupOverflow, int detonateCooldown, int chainBuffTicks) {
        this(mainChain, focusChain, groupOverflow, detonateCooldown, chainBuffTicks,
                MomentumPhase.GROWTH.ordinal(), 1.0f, (byte) 0, false);
    }

    public ChainStateSyncPacket(List<ChainEntry> mainChain, List<ChainEntry> focusChain,
                                float groupOverflow, int detonateCooldown, int chainBuffTicks,
                                int momentumPhase, float momentumMultiplier, byte tier, boolean overflowCharged) {
        this.mainChain = mainChain;
        this.focusChain = focusChain;
        this.groupOverflow = groupOverflow;
        this.detonateCooldown = detonateCooldown;
        this.chainBuffTicks = chainBuffTicks;
        this.momentumPhase = (byte) momentumPhase;
        this.momentumMultiplier = momentumMultiplier;
        this.tier = tier;
        this.overflowCharged = overflowCharged;
    }

    public static void encode(ChainStateSyncPacket msg, FriendlyByteBuf buf) {
        writeChain(msg.mainChain, buf);
        writeChain(msg.focusChain, buf);
        buf.writeFloat(msg.groupOverflow);
        buf.writeInt(msg.detonateCooldown);
        buf.writeInt(msg.chainBuffTicks);
        buf.writeByte(msg.momentumPhase);
        buf.writeFloat(msg.momentumMultiplier);
        buf.writeByte(msg.tier);
        buf.writeBoolean(msg.overflowCharged);
    }

    private static void writeChain(List<ChainEntry> chain, FriendlyByteBuf buf) {
        buf.writeByte(chain.size());
        for (ChainEntry entry : chain) {
            buf.writeUtf(entry.element().getId());
            buf.writeLong(entry.lastUsedTime());
            buf.writeFloat(entry.contribution());
        }
    }

    private static List<ChainEntry> readChain(FriendlyByteBuf buf) {
        int count = buf.readByte();
        List<ChainEntry> list = new ArrayList<>();
        for (int i = 0; i < count; i++) {
            Element element = org.tp.tcdex.element.ElementManager.parseElement(buf.readUtf());
            long time = buf.readLong();
            float contribution = buf.readFloat();
            if (element != null) {
                list.add(new ChainEntry(element, time, contribution));
            }
        }
        return list;
    }

    public static ChainStateSyncPacket decode(FriendlyByteBuf buf) {
        List<ChainEntry> main = readChain(buf);
        List<ChainEntry> focus = readChain(buf);
        float group = buf.readFloat();
        int cooldown = buf.readInt();
        int buff = buf.readInt();
        byte phase = buf.readByte();
        float mult = buf.readFloat();
        byte tier = buf.readByte();
        boolean charged = buf.readBoolean();
        return new ChainStateSyncPacket(main, focus, group, cooldown, buff, phase, mult, tier, charged);
    }

    public static void handle(ChainStateSyncPacket msg, Supplier<NetworkEvent.Context> ctx) {
        ctx.get().enqueueWork(() -> ChainHud.sync(msg.mainChain, msg.focusChain,
                msg.groupOverflow, msg.detonateCooldown, msg.chainBuffTicks,
                msg.momentumPhase, msg.momentumMultiplier, msg.tier, msg.overflowCharged));
        ctx.get().setPacketHandled(true);
    }
}
