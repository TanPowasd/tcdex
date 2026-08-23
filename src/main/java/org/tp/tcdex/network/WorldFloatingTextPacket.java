package org.tp.tcdex.network;

import net.minecraft.core.registries.Registries;
import net.minecraft.network.FriendlyByteBuf;
import net.minecraft.network.chat.Component;
import net.minecraft.resources.ResourceKey;
import net.minecraft.resources.ResourceLocation;
import net.minecraft.world.level.Level;
import net.minecraftforge.api.distmarker.Dist;
import net.minecraftforge.fml.DistExecutor;
import net.minecraftforge.network.NetworkEvent;
import org.tp.tcdex.hud.FloatingWorldTextHud;

import java.util.function.Supplier;

/**
 * 世界空间浮动文字包（服务端 → 附近玩家）。
 *
 * <p>高频微反馈（二元组合名等）在伤害发生的<b>世界位置</b>渲染，
 * 而不是打到屏幕中央——借鉴原神的反馈位置学。客户端由
 * {@link FloatingWorldTextHud} 在 LevelStage 阶段做公告牌文字渲染。</p>
 */
public class WorldFloatingTextPacket {

    private final ResourceKey<Level> dimension;
    private final double x;
    private final double y;
    private final double z;
    private final Component text;

    public WorldFloatingTextPacket(ResourceKey<Level> dimension, double x, double y, double z, Component text) {
        this.dimension = dimension;
        this.x = x;
        this.y = y;
        this.z = z;
        this.text = text;
    }

    public static void encode(WorldFloatingTextPacket msg, FriendlyByteBuf buf) {
        buf.writeResourceLocation(msg.dimension.location());
        buf.writeDouble(msg.x);
        buf.writeDouble(msg.y);
        buf.writeDouble(msg.z);
        buf.writeComponent(msg.text);
    }

    public static WorldFloatingTextPacket decode(FriendlyByteBuf buf) {
        ResourceKey<Level> dimension = ResourceKey.create(Registries.DIMENSION,
                buf.readResourceLocation());
        return new WorldFloatingTextPacket(dimension, buf.readDouble(), buf.readDouble(),
                buf.readDouble(), buf.readComponent());
    }

    public static void handle(WorldFloatingTextPacket msg, Supplier<NetworkEvent.Context> ctx) {
        ctx.get().enqueueWork(() ->
                DistExecutor.unsafeRunWhenOn(Dist.CLIENT,
                        () -> () -> FloatingWorldTextHud.add(msg.dimension, msg.x, msg.y, msg.z, msg.text)));
        ctx.get().setPacketHandled(true);
    }
}
