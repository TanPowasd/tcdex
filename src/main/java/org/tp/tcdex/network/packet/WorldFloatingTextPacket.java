package org.tp.tcdex.network.packet;

import net.minecraft.core.registries.Registries;
import net.minecraft.network.FriendlyByteBuf;
import net.minecraft.network.chat.Component;
import net.minecraft.resources.ResourceKey;
import net.minecraft.world.level.Level;
import net.minecraftforge.network.NetworkEvent;
import org.tp.tcdex.network.TcdexNetwork;
import org.tp.tcdex.state.client.ClientCombatStateCache;

import java.util.function.Supplier;

/**
 * 世界空间浮动文字包（S2C）。
 */
public final class WorldFloatingTextPacket {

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
        ResourceKey<Level> dim = ResourceKey.create(Registries.DIMENSION, buf.readResourceLocation());
        return new WorldFloatingTextPacket(dim, buf.readDouble(), buf.readDouble(), buf.readDouble(), buf.readComponent());
    }

    public static void handle(WorldFloatingTextPacket msg, Supplier<NetworkEvent.Context> ctx) {
        TcdexNetwork.handleOnClient(ctx,
                () -> ClientCombatStateCache.addFloatingWorldText(msg.dimension, msg.x, msg.y, msg.z, msg.text));
    }
}
