package org.tp.tcdex.client.key;

import com.mojang.blaze3d.platform.InputConstants;
import net.minecraft.client.KeyMapping;
import net.minecraft.client.Minecraft;
import net.minecraftforge.client.event.InputEvent;
import net.minecraftforge.client.event.RegisterKeyMappingsEvent;
import net.minecraftforge.eventbus.api.IEventBus;
import org.lwjgl.glfw.GLFW;
import org.tp.tcdex.client.hud.DestinyHudStyle;
import org.tp.tcdex.network.TcdexNetwork;
import org.tp.tcdex.network.packet.ChainActionPacket;
import org.tp.tcdex.network.packet.ElementBurstActivatePacket;
import org.tp.tcdex.network.packet.TranscendenceActivatePacket;

/**
 * TCDEX 客户端快捷键定义与按键事件派发（仅发送 C2S 请求，所有冷却/条件在服务端权威校验）。
 */
public final class TcdexKeybinds {

    public static final String CATEGORY = "key.categories.tcdex";

    /** 超越激活（默认 V） */
    public static final KeyMapping TRANSCENDENCE = key("key.tcdex.transcendence", GLFW.GLFW_KEY_V);
    /** 元素爆发（默认 X） */
    public static final KeyMapping ELEMENT_BURST = key("key.tcdex.element_burst", GLFW.GLFW_KEY_X);
    /** 原命交响单键（默认 C）：自适应派发破绽命定终结、多人协奏支援射线或和弦终章奏鸣 */
    public static final KeyMapping CHAIN_ACTION = key("key.tcdex.chain_action", GLFW.GLFW_KEY_C);

    private TcdexKeybinds() {
    }

    private static KeyMapping key(String name, int keyCode) {
        return new KeyMapping(name, InputConstants.Type.KEYSYM, keyCode, CATEGORY);
    }

    public static void register(IEventBus modEventBus, IEventBus forgeBus) {
        modEventBus.addListener(TcdexKeybinds::onRegisterKeyMappings);
        forgeBus.addListener(TcdexKeybinds::onKeyInput);
    }

    private static void onRegisterKeyMappings(RegisterKeyMappingsEvent event) {
        event.register(TRANSCENDENCE);
        event.register(ELEMENT_BURST);
        event.register(CHAIN_ACTION);
    }

    private static void onKeyInput(InputEvent.Key event) {
        while (TRANSCENDENCE.consumeClick()) {
            TcdexNetwork.sendToServer(new TranscendenceActivatePacket());
        }
        while (ELEMENT_BURST.consumeClick()) {
            TcdexNetwork.sendToServer(new ElementBurstActivatePacket());
        }
        while (CHAIN_ACTION.consumeClick()) {
            Minecraft mc = Minecraft.getInstance();
            var aimed = DestinyHudStyle.pickCrosshairLiving(mc, 24.0);
            int aimedId = aimed != null ? aimed.getId()
                    : (mc.crosshairPickEntity != null ? mc.crosshairPickEntity.getId() : -1);
            TcdexNetwork.sendToServer(new ChainActionPacket(aimedId));
        }
    }
}
