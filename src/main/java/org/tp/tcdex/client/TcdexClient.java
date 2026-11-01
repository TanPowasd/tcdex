package org.tp.tcdex.client;

import net.minecraft.client.Minecraft;
import net.minecraft.network.chat.Component;
import net.minecraft.world.item.ItemStack;
import net.minecraftforge.client.event.ClientPlayerNetworkEvent;
import net.minecraftforge.client.event.RenderGuiEvent;
import net.minecraftforge.event.TickEvent;
import net.minecraftforge.event.entity.player.ItemTooltipEvent;
import net.minecraftforge.eventbus.api.IEventBus;
import org.tp.tcdex.client.hud.ChainSymphonyOverlay;
import org.tp.tcdex.client.hud.ChainTitleOverlay;
import org.tp.tcdex.client.hud.ElementEnergyOverlay;
import org.tp.tcdex.client.hud.LightLevelOverlay;
import org.tp.tcdex.client.hud.MonsterTargetOverlay;
import org.tp.tcdex.client.hud.PlayerBuffOverlay;
import org.tp.tcdex.client.hud.PlayerShieldOverlay;
import org.tp.tcdex.client.key.TcdexKeybinds;
import org.tp.tcdex.client.render.FloatingWorldTextRenderer;
import org.tp.tcdex.domain.light.EquipmentLightEvaluator;
import org.tp.tcdex.state.client.ClientCombatStateCache;

/**
 * TCDEX 纯客户端总装入口（仅在 {@code Dist.CLIENT} 环境下由 {@code DistExecutor} 激活，绝不被服务端类加载）。
 */
public final class TcdexClient {

    private TcdexClient() {
    }

    public static void init(IEventBus modEventBus, IEventBus forgeBus) {
        TcdexKeybinds.register(modEventBus, forgeBus);
        forgeBus.addListener(TcdexClient::onClientTick);
        forgeBus.addListener(TcdexClient::onLoggingOut);
        forgeBus.addListener(TcdexClient::onItemTooltip);
        forgeBus.addListener(MonsterTargetOverlay::onRenderNameTag);
        forgeBus.addListener(PlayerShieldOverlay::onRenderGuiPre);
        forgeBus.addListener(PlayerShieldOverlay::onBossBarProgress);
        forgeBus.addListener(PlayerShieldOverlay::onRenderGuiOverlayPre);
        forgeBus.addListener(TcdexClient::onRenderGuiPost);
        forgeBus.addListener(FloatingWorldTextRenderer::onRenderLevelStage);
    }

    private static void onClientTick(TickEvent.ClientTickEvent event) {
        if (event.phase != TickEvent.Phase.END) {
            return;
        }
        LightLevelOverlay.tick();
        Minecraft mc = Minecraft.getInstance();
        if (mc.level == null) {
            ClientCombatStateCache.clearAll();
        } else {
            ClientCombatStateCache.pruneDeadEntities(id -> mc.level.getEntity(id) != null);
        }
    }

    private static void onLoggingOut(ClientPlayerNetworkEvent.LoggingOut event) {
        ClientCombatStateCache.clearAll();
    }

    private static void onItemTooltip(ItemTooltipEvent event) {
        ItemStack stack = event.getItemStack();
        if (EquipmentLightEvaluator.isInitializedToolOrArmor(stack)) {
            event.getToolTip().add(Component.translatable("tooltip.tcdex.light_level",
                    EquipmentLightEvaluator.getItemLightLevel(stack)));
        }
    }

    private static void onRenderGuiPost(RenderGuiEvent.Post event) {
        PlayerShieldOverlay.render(event);
        ElementEnergyOverlay.render(event);
        ChainSymphonyOverlay.render(event);
        PlayerBuffOverlay.render(event);
        MonsterTargetOverlay.render(event);
        ChainTitleOverlay.render(event);
        LightLevelOverlay.render(event);
    }
}
