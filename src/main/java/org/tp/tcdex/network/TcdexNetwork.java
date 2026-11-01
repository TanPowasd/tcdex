package org.tp.tcdex.network;

import net.minecraft.server.level.ServerPlayer;
import net.minecraft.world.entity.Entity;
import net.minecraftforge.api.distmarker.Dist;
import net.minecraftforge.fml.DistExecutor;
import net.minecraftforge.network.NetworkDirection;
import net.minecraftforge.network.NetworkEvent;
import net.minecraftforge.network.NetworkRegistry;
import net.minecraftforge.network.PacketDistributor;
import net.minecraftforge.network.simple.SimpleChannel;
import org.tp.tcdex.core.TcdexConstants;
import org.tp.tcdex.network.packet.ChainActionPacket;
import org.tp.tcdex.network.packet.ChainFeedbackPacket;
import org.tp.tcdex.network.packet.ChainStateSyncPacket;
import org.tp.tcdex.network.packet.ElementBurstActivatePacket;
import org.tp.tcdex.network.packet.MonsterAuraSyncPacket;
import org.tp.tcdex.network.packet.MonsterCombatSyncPacket;
import org.tp.tcdex.network.packet.MonsterShieldSyncPacket;
import org.tp.tcdex.network.packet.PlayerStateSyncPacket;
import org.tp.tcdex.network.packet.TranscendenceActivatePacket;
import org.tp.tcdex.network.packet.WorldFloatingTextPacket;

import java.util.Optional;
import java.util.function.BiConsumer;
import java.util.function.Consumer;
import java.util.function.Supplier;

/**
 * TCDEX 网络通道注册与双向协议安全门。
 */
public final class TcdexNetwork {

    public static final String PROTOCOL_VERSION = "8";

    public static final SimpleChannel CHANNEL = NetworkRegistry.newSimpleChannel(
            TcdexConstants.id("main"),
            () -> PROTOCOL_VERSION,
            PROTOCOL_VERSION::equals,
            PROTOCOL_VERSION::equals
    );

    private static volatile Consumer<ServerPlayer> transcendenceHandler = p -> {};
    private static volatile Consumer<ServerPlayer> elementBurstHandler = p -> {};
    private static volatile BiConsumer<ServerPlayer, Integer> chainActionHandler = (p, aimedId) -> {};

    private TcdexNetwork() {
    }

    public static void register() {
        int id = 0;
        CHANNEL.registerMessage(id++, PlayerStateSyncPacket.class,
                PlayerStateSyncPacket::encode, PlayerStateSyncPacket::decode, PlayerStateSyncPacket::handle,
                Optional.of(NetworkDirection.PLAY_TO_CLIENT));
        CHANNEL.registerMessage(id++, MonsterShieldSyncPacket.class,
                MonsterShieldSyncPacket::encode, MonsterShieldSyncPacket::decode, MonsterShieldSyncPacket::handle,
                Optional.of(NetworkDirection.PLAY_TO_CLIENT));
        CHANNEL.registerMessage(id++, TranscendenceActivatePacket.class,
                TranscendenceActivatePacket::encode, TranscendenceActivatePacket::decode, TranscendenceActivatePacket::handle,
                Optional.of(NetworkDirection.PLAY_TO_SERVER));
        CHANNEL.registerMessage(id++, MonsterAuraSyncPacket.class,
                MonsterAuraSyncPacket::encode, MonsterAuraSyncPacket::decode, MonsterAuraSyncPacket::handle,
                Optional.of(NetworkDirection.PLAY_TO_CLIENT));
        CHANNEL.registerMessage(id++, ElementBurstActivatePacket.class,
                ElementBurstActivatePacket::encode, ElementBurstActivatePacket::decode, ElementBurstActivatePacket::handle,
                Optional.of(NetworkDirection.PLAY_TO_SERVER));
        CHANNEL.registerMessage(id++, ChainActionPacket.class,
                ChainActionPacket::encode, ChainActionPacket::decode, ChainActionPacket::handle,
                Optional.of(NetworkDirection.PLAY_TO_SERVER));
        CHANNEL.registerMessage(id++, ChainStateSyncPacket.class,
                ChainStateSyncPacket::encode, ChainStateSyncPacket::decode, ChainStateSyncPacket::handle,
                Optional.of(NetworkDirection.PLAY_TO_CLIENT));
        CHANNEL.registerMessage(id++, MonsterCombatSyncPacket.class,
                MonsterCombatSyncPacket::encode, MonsterCombatSyncPacket::decode, MonsterCombatSyncPacket::handle,
                Optional.of(NetworkDirection.PLAY_TO_CLIENT));
        CHANNEL.registerMessage(id++, ChainFeedbackPacket.class,
                ChainFeedbackPacket::encode, ChainFeedbackPacket::decode, ChainFeedbackPacket::handle,
                Optional.of(NetworkDirection.PLAY_TO_CLIENT));
        CHANNEL.registerMessage(id, WorldFloatingTextPacket.class,
                WorldFloatingTextPacket::encode, WorldFloatingTextPacket::decode, WorldFloatingTextPacket::handle,
                Optional.of(NetworkDirection.PLAY_TO_CLIENT));
    }

    public static void bindServerActions(
            Consumer<ServerPlayer> onTranscendence,
            Consumer<ServerPlayer> onElementBurst,
            BiConsumer<ServerPlayer, Integer> onChainAction
    ) {
        transcendenceHandler = onTranscendence != null ? onTranscendence : p -> {};
        elementBurstHandler = onElementBurst != null ? onElementBurst : p -> {};
        chainActionHandler = onChainAction != null ? onChainAction : (p, aimedId) -> {};
    }

    public static void dispatchTranscendence(ServerPlayer sender) {
        transcendenceHandler.accept(sender);
    }

    public static void dispatchElementBurst(ServerPlayer sender) {
        elementBurstHandler.accept(sender);
    }

    public static void dispatchChainAction(ServerPlayer sender, int aimedEntityId) {
        chainActionHandler.accept(sender, aimedEntityId);
    }

    public static void sendToPlayer(ServerPlayer player, Object packet) {
        CHANNEL.send(PacketDistributor.PLAYER.with(() -> player), packet);
    }

    public static void sendToTracking(Entity entity, Object packet) {
        CHANNEL.send(PacketDistributor.TRACKING_ENTITY.with(() -> entity), packet);
    }

    public static void sendToTrackingAndSelf(Entity entity, Object packet) {
        CHANNEL.send(PacketDistributor.TRACKING_ENTITY_AND_SELF.with(() -> entity), packet);
    }

    public static void sendToNear(PacketDistributor.TargetPoint targetPoint, Object packet) {
        CHANNEL.send(PacketDistributor.NEAR.with(() -> targetPoint), packet);
    }

    public static void sendToServer(Object packet) {
        CHANNEL.sendToServer(packet);
    }

    public static void handleOnClient(Supplier<NetworkEvent.Context> ctx, Runnable action) {
        NetworkEvent.Context context = ctx.get();
        context.setPacketHandled(true);
        if (context.getDirection() != NetworkDirection.PLAY_TO_CLIENT) {
            return;
        }
        context.enqueueWork(() -> DistExecutor.unsafeRunWhenOn(Dist.CLIENT, () -> action::run));
    }

    @FunctionalInterface
    public interface ServerAction {
        void run(ServerPlayer sender);
    }

    public static void handleOnServer(Supplier<NetworkEvent.Context> ctx, ServerAction action) {
        NetworkEvent.Context context = ctx.get();
        context.setPacketHandled(true);
        if (context.getDirection() != NetworkDirection.PLAY_TO_SERVER) {
            return;
        }
        ServerPlayer sender = context.getSender();
        if (sender == null) {
            return;
        }
        context.enqueueWork(() -> action.run(sender));
    }

    public static int readBoundedSize(int raw, int max) {
        return Math.max(0, Math.min(raw, max));
    }
}
