package org.tp.tcdex.client;

import com.mojang.blaze3d.platform.InputConstants;
import net.minecraft.client.KeyMapping;
import net.minecraftforge.api.distmarker.Dist;
import net.minecraftforge.client.event.InputEvent;
import net.minecraftforge.client.event.RegisterKeyMappingsEvent;
import net.minecraftforge.eventbus.api.IEventBus;
import net.minecraftforge.eventbus.api.SubscribeEvent;
import net.minecraftforge.fml.common.Mod;
import org.lwjgl.glfw.GLFW;
import org.tp.tcdex.Tcdex;
import org.tp.tcdex.chain.ChainActionType;
import org.tp.tcdex.network.ChainActionPacket;
import org.tp.tcdex.network.ElementBurstActivatePacket;
import org.tp.tcdex.network.PacketHandler;
import org.tp.tcdex.network.TranscendenceActivatePacket;

/**
 * TCDEX 全部客户端按键（唯一注册处）。
 *
 * <p>此前三个按键各有一个类，每个都在 {@code register()} 里同时做
 * {@code modEventBus.addListener} + {@code MinecraftForge.EVENT_BUS.register(自身)}，
 * 而类上又带 {@code @Mod.EventBusSubscriber} 会自动注册一次——三份相同的样板、
 * 一次冗余注册，且都用了已废弃的 {@code FMLJavaModLoadingContext.get()}。</p>
 *
 * <p>现在：类注解负责 FORGE 总线（输入事件），{@link #register(IEventBus)} 只挂
 * mod 总线的按键注册监听，modEventBus 由 mod 主类传入。</p>
 */
@Mod.EventBusSubscriber(modid = Tcdex.MODID, bus = Mod.EventBusSubscriber.Bus.FORGE, value = Dist.CLIENT)
public final class TcdexKeybinds {

    private static final String CATEGORY = "key.categories.tcdex";

    /** 超越激活（默认 V） */
    private static final KeyMapping TRANSCENDENCE = key("key.tcdex.transcendence", GLFW.GLFW_KEY_V);
    /** 元素爆发（默认 X） */
    private static final KeyMapping ELEMENT_BURST = key("key.tcdex.element_burst", GLFW.GLFW_KEY_X);
    /** 智能连携：目标破绽则终结，否则引爆（默认 C） */
    private static final KeyMapping CHAIN_SMART = key("key.tcdex.chain_smart", GLFW.GLFW_KEY_C);
    /** 连携引爆（默认 R） */
    private static final KeyMapping CHAIN_DETONATE = key("key.tcdex.chain_detonate", GLFW.GLFW_KEY_R);
    /** 命定终结（默认 F） */
    private static final KeyMapping CHAIN_FINISHER = key("key.tcdex.chain_finisher", GLFW.GLFW_KEY_F);

    private TcdexKeybinds() {
    }

    private static KeyMapping key(String name, int keyCode) {
        return new KeyMapping(name, InputConstants.Type.KEYSYM, keyCode, CATEGORY);
    }

    /** 由 mod 主类在客户端环境调用，挂载按键注册监听 */
    public static void register(IEventBus modEventBus) {
        modEventBus.addListener(TcdexKeybinds::onRegisterKeyMappings);
    }

    private static void onRegisterKeyMappings(RegisterKeyMappingsEvent event) {
        event.register(TRANSCENDENCE);
        event.register(ELEMENT_BURST);
        event.register(CHAIN_SMART);
        event.register(CHAIN_DETONATE);
        event.register(CHAIN_FINISHER);
    }

    /**
     * 按键输入 → 发送 C2S 请求包。
     *
     * <p>所有实际条件（能量/冷却/链状态/目标合法性）都在服务端校验，
     * 客户端只是请求方。</p>
     */
    @SubscribeEvent
    public static void onKeyInput(InputEvent.Key event) {
        if (TRANSCENDENCE.consumeClick()) {
            PacketHandler.CHANNEL.sendToServer(new TranscendenceActivatePacket());
        }
        if (ELEMENT_BURST.consumeClick()) {
            PacketHandler.CHANNEL.sendToServer(new ElementBurstActivatePacket());
        }
        if (CHAIN_SMART.consumeClick()) {
            PacketHandler.CHANNEL.sendToServer(new ChainActionPacket(ChainActionType.SMART));
        }
        if (CHAIN_DETONATE.consumeClick()) {
            PacketHandler.CHANNEL.sendToServer(new ChainActionPacket(ChainActionType.DETONATE));
        }
        if (CHAIN_FINISHER.consumeClick()) {
            PacketHandler.CHANNEL.sendToServer(new ChainActionPacket(ChainActionType.FINISHER));
        }
    }
}
