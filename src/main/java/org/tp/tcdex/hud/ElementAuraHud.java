package org.tp.tcdex.hud;

import net.minecraft.client.Minecraft;
import net.minecraft.client.gui.Font;
import net.minecraft.client.gui.GuiGraphics;
import net.minecraft.network.chat.Component;
import net.minecraft.network.chat.MutableComponent;
import net.minecraft.network.chat.TextColor;
import net.minecraft.world.entity.Entity;
import net.minecraft.world.entity.LivingEntity;
import net.minecraft.world.entity.player.Player;
import net.minecraft.world.phys.EntityHitResult;
import net.minecraft.world.phys.HitResult;
import net.minecraftforge.api.distmarker.Dist;
import net.minecraftforge.client.event.RenderGuiEvent;
import net.minecraftforge.client.event.RenderNameTagEvent;
import net.minecraftforge.event.TickEvent;
import net.minecraftforge.eventbus.api.SubscribeEvent;
import net.minecraftforge.fml.common.Mod;
import org.tp.tcdex.Config;
import org.tp.tcdex.Tcdex;
import org.tp.tcdex.element.Element;
import org.tp.tcdex.element.ElementManager;

import java.util.HashMap;
import java.util.Locale;
import java.util.Map;

/**
 * 元素附着 HUD（命运2/原神风格）：
 * <ul>
 *   <li>名字标签：带元素附着的怪物名字后追加彩色「[元素+元素 附着]」标记</li>
 *   <li>准星目标：瞄准目标时在准星下方列出当前附着元素与附着量</li>
 * </ul>
 * 数据由 {@link org.tp.tcdex.network.MonsterAuraSyncPacket} 从服务端同步。
 *
 * <p><b>名字标签构建为线性复杂度</b>：旧实现在循环里反复
 * {@code suffix = suffix.copy().append(...)}，每次都<b>整体拷贝</b>已构建的组件树（O(n²) 分配），
 * 而名字标签是每帧、对每个可见实体渲染的。现在只建一次 {@link MutableComponent} 原地追加。</p>
 */
@Mod.EventBusSubscriber(modid = Tcdex.MODID, bus = Mod.EventBusSubscriber.Bus.FORGE, value = Dist.CLIENT)
public class ElementAuraHud {

    /** 实体 id → (元素 → 附着量) */
    private static final Map<Integer, Map<Element, Float>> AURA_CACHE = new HashMap<>();

    /** 准星列表行高（px） */
    private static final int LINE_HEIGHT = 10;
    /** 准星列表纵向偏移：为失衡/破绽量表（MonsterBreakHud）让位 */
    private static final int CROSSHAIR_Y_OFFSET = 28;

    private ElementAuraHud() {
    }

    /** 网络包同步入口 */
    public static void onAuraSync(int entityId, String elementId, float aura) {
        Element element = ElementManager.parseElement(elementId);
        if (element == null) {
            AURA_CACHE.remove(entityId);
            return;
        }
        if (aura <= 0) {
            Map<Element, Float> auras = AURA_CACHE.get(entityId);
            if (auras != null) {
                auras.remove(element);
                if (auras.isEmpty()) {
                    AURA_CACHE.remove(entityId);
                }
            }
            return;
        }
        AURA_CACHE.computeIfAbsent(entityId, k -> new HashMap<>()).put(element, aura);
    }

    /** 名字标签：彩色 [元素附着] 标记 */
    @SubscribeEvent
    public static void onRenderNameTag(RenderNameTagEvent event) {
        if (!Config.monsterAuraHud) {
            return;
        }
        Entity entity = event.getEntity();
        if (!(entity instanceof LivingEntity living) || living instanceof Player) {
            return;
        }
        Map<Element, Float> auras = AURA_CACHE.get(living.getId());
        if (auras == null || auras.isEmpty()) {
            return;
        }
        MutableComponent suffix = Component.literal(" [");
        boolean first = true;
        for (Element element : auras.keySet()) {
            if (!first) {
                suffix.append("+");
            }
            first = false;
            suffix.append(elementName(element));
        }
        suffix.append("附着]");
        event.setContent(event.getContent().copy().append(suffix));
    }

    /** 准星目标：显示附着元素与附着量 */
    @SubscribeEvent
    public static void onRenderHud(RenderGuiEvent.Post event) {
        if (!Config.monsterAuraHud) {
            return;
        }
        Minecraft mc = Minecraft.getInstance();
        if (mc.player == null || mc.options.hideGui || mc.hitResult == null) {
            return;
        }
        HitResult hit = mc.hitResult;
        if (!(hit instanceof EntityHitResult entityHit) || !(entityHit.getEntity() instanceof LivingEntity living)
                || living instanceof Player || !living.isAlive()) {
            return;
        }
        Map<Element, Float> auras = AURA_CACHE.get(living.getId());
        if (auras == null || auras.isEmpty()) {
            return;
        }

        GuiGraphics graphics = event.getGuiGraphics();
        Font font = mc.font;
        var window = event.getWindow();
        int centerX = window.getGuiScaledWidth() / 2;
        int y = window.getGuiScaledHeight() / 2 + CROSSHAIR_Y_OFFSET;
        int index = 0;
        for (Map.Entry<Element, Float> entry : auras.entrySet()) {
            Element element = entry.getKey();
            String text = String.format(Locale.ROOT, "%s %.1f",
                    elementName(element).getString(), Math.max(0.0f, entry.getValue()));
            graphics.drawString(font, text, centerX - font.width(text) / 2,
                    y + index * LINE_HEIGHT, element.getColor());
            index++;
        }
    }

    /** 元素本地化名（带元素色） */
    private static MutableComponent elementName(Element element) {
        return Component.translatable("modifier.tcdex.elemental.element." + element.getId())
                .withStyle(style -> style.withColor(TextColor.fromRgb(element.getColor())));
    }

    /** 惰性清理：移除已不存在的实体缓存（每客户端 tick 一次） */
    @SubscribeEvent
    public static void onClientTick(TickEvent.ClientTickEvent event) {
        if (event.phase != TickEvent.Phase.END) {
            return;
        }
        Minecraft mc = Minecraft.getInstance();
        if (mc.level == null) {
            AURA_CACHE.clear();
            return;
        }
        AURA_CACHE.keySet().removeIf(id -> mc.level.getEntity(id) == null);
    }
}
