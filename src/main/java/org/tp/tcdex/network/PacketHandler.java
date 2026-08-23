package org.tp.tcdex.network;

import net.minecraft.resources.ResourceLocation;
import net.minecraftforge.network.NetworkRegistry;
import net.minecraftforge.network.simple.SimpleChannel;
import org.tp.tcdex.Tcdex;

/**
 * TCDEX 网络通道（SimpleChannel）。
 */
public final class PacketHandler {

    private static final String PROTOCOL_VERSION = "5";

    public static final SimpleChannel CHANNEL = NetworkRegistry.newSimpleChannel(
            ResourceLocation.fromNamespaceAndPath(Tcdex.MODID, "main"),
            () -> PROTOCOL_VERSION,
            PROTOCOL_VERSION::equals,
            PROTOCOL_VERSION::equals);

    private PacketHandler() {
    }

    /** 注册全部数据包（在 mod 构造早期调用） */
    public static void register() {
        CHANNEL.registerMessage(0, PlayerStateSyncPacket.class,
                PlayerStateSyncPacket::encode,
                PlayerStateSyncPacket::decode,
                PlayerStateSyncPacket::handle);
        CHANNEL.registerMessage(1, MonsterShieldSyncPacket.class,
                MonsterShieldSyncPacket::encode,
                MonsterShieldSyncPacket::decode,
                MonsterShieldSyncPacket::handle);
        CHANNEL.registerMessage(2, TranscendenceActivatePacket.class,
                TranscendenceActivatePacket::encode,
                TranscendenceActivatePacket::decode,
                TranscendenceActivatePacket::handle);
        CHANNEL.registerMessage(3, MonsterAuraSyncPacket.class,
                MonsterAuraSyncPacket::encode,
                MonsterAuraSyncPacket::decode,
                MonsterAuraSyncPacket::handle);
        CHANNEL.registerMessage(4, ElementBurstActivatePacket.class,
                ElementBurstActivatePacket::encode,
                ElementBurstActivatePacket::decode,
                ElementBurstActivatePacket::handle);
        CHANNEL.registerMessage(5, ChainActionPacket.class,
                ChainActionPacket::encode,
                ChainActionPacket::decode,
                ChainActionPacket::handle);
        CHANNEL.registerMessage(6, ChainStateSyncPacket.class,
                ChainStateSyncPacket::encode,
                ChainStateSyncPacket::decode,
                ChainStateSyncPacket::handle);
        CHANNEL.registerMessage(7, MonsterCombatSyncPacket.class,
                MonsterCombatSyncPacket::encode,
                MonsterCombatSyncPacket::decode,
                MonsterCombatSyncPacket::handle);
        CHANNEL.registerMessage(8, ChainFeedbackPacket.class,
                ChainFeedbackPacket::encode,
                ChainFeedbackPacket::decode,
                ChainFeedbackPacket::handle);
        CHANNEL.registerMessage(9, WorldFloatingTextPacket.class,
                WorldFloatingTextPacket::encode,
                WorldFloatingTextPacket::decode,
                WorldFloatingTextPacket::handle);
    }
}
