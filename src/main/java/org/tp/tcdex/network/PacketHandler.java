package org.tp.tcdex.network;

import net.minecraft.resources.ResourceLocation;
import net.minecraft.server.level.ServerPlayer;
import net.minecraftforge.api.distmarker.Dist;
import net.minecraftforge.fml.DistExecutor;
import net.minecraftforge.network.NetworkDirection;
import net.minecraftforge.network.NetworkEvent;
import net.minecraftforge.network.NetworkRegistry;
import net.minecraftforge.network.simple.SimpleChannel;
import org.tp.tcdex.Tcdex;

import javax.annotation.Nullable;
import java.util.function.Supplier;

/**
 * TCDEX 网络通道（SimpleChannel）与包处理安全门。
 *
 * <p><b>方向校验</b>：SimpleChannel 在两侧都注册同一批消息，因此一个精心构造的包
 * 可以从「错误的方向」抵达。服务端 → 客户端的包若在专用服务器上被处理，
 * 会触碰只存在于客户端的 HUD 类，直接 {@code NoClassDefFoundError} 崩服。
 * {@link #handleOnClient} / {@link #handleOnServer} 强制校验方向，
 * 并把客户端逻辑包在 {@link DistExecutor} 里——客户端类引用只在客户端被解析。</p>
 */
public final class PacketHandler {

    private static final String PROTOCOL_VERSION = "6";

    public static final SimpleChannel CHANNEL = NetworkRegistry.newSimpleChannel(
            ResourceLocation.fromNamespaceAndPath(Tcdex.MODID, "main"),
            () -> PROTOCOL_VERSION,
            PROTOCOL_VERSION::equals,
            PROTOCOL_VERSION::equals);

    private PacketHandler() {
    }

    /** 注册全部数据包（在 mod 构造早期调用） */
    public static void register() {
        int id = 0;
        CHANNEL.registerMessage(id++, PlayerStateSyncPacket.class,
                PlayerStateSyncPacket::encode, PlayerStateSyncPacket::decode, PlayerStateSyncPacket::handle);
        CHANNEL.registerMessage(id++, MonsterShieldSyncPacket.class,
                MonsterShieldSyncPacket::encode, MonsterShieldSyncPacket::decode, MonsterShieldSyncPacket::handle);
        CHANNEL.registerMessage(id++, TranscendenceActivatePacket.class,
                TranscendenceActivatePacket::encode, TranscendenceActivatePacket::decode, TranscendenceActivatePacket::handle);
        CHANNEL.registerMessage(id++, MonsterAuraSyncPacket.class,
                MonsterAuraSyncPacket::encode, MonsterAuraSyncPacket::decode, MonsterAuraSyncPacket::handle);
        CHANNEL.registerMessage(id++, ElementBurstActivatePacket.class,
                ElementBurstActivatePacket::encode, ElementBurstActivatePacket::decode, ElementBurstActivatePacket::handle);
        CHANNEL.registerMessage(id++, ChainActionPacket.class,
                ChainActionPacket::encode, ChainActionPacket::decode, ChainActionPacket::handle);
        CHANNEL.registerMessage(id++, ChainStateSyncPacket.class,
                ChainStateSyncPacket::encode, ChainStateSyncPacket::decode, ChainStateSyncPacket::handle);
        CHANNEL.registerMessage(id++, MonsterCombatSyncPacket.class,
                MonsterCombatSyncPacket::encode, MonsterCombatSyncPacket::decode, MonsterCombatSyncPacket::handle);
        CHANNEL.registerMessage(id++, ChainFeedbackPacket.class,
                ChainFeedbackPacket::encode, ChainFeedbackPacket::decode, ChainFeedbackPacket::handle);
        CHANNEL.registerMessage(id, WorldFloatingTextPacket.class,
                WorldFloatingTextPacket::encode, WorldFloatingTextPacket::decode, WorldFloatingTextPacket::handle);
    }

    // ===== 处理安全门 =====

    /**
     * 处理一个「服务端 → 客户端」包。
     *
     * @param ctx    网络上下文
     * @param action 客户端侧动作（其内部对客户端类的引用只在客户端加载）
     */
    public static void handleOnClient(Supplier<NetworkEvent.Context> ctx, Runnable action) {
        NetworkEvent.Context context = ctx.get();
        context.setPacketHandled(true);
        if (context.getDirection() != NetworkDirection.PLAY_TO_CLIENT) {
            return; // 方向错误：丢弃，绝不在服务端触碰客户端类
        }
        context.enqueueWork(() -> DistExecutor.unsafeRunWhenOn(Dist.CLIENT, () -> action::run));
    }

    /**
     * 处理一个「客户端 → 服务端」包。
     *
     * @param ctx    网络上下文
     * @param action 服务端侧动作，接收已校验的发送者
     */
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

    /** 服务端包动作 */
    @FunctionalInterface
    public interface ServerAction {
        void run(ServerPlayer sender);
    }

    /** 读取受限长度的集合大小，防御恶意包声明的超大长度 */
    public static int readBoundedSize(int raw, int max) {
        return Math.max(0, Math.min(raw, max));
    }
}
