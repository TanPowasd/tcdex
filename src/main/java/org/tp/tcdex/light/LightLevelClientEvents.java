package org.tp.tcdex.light;

import net.minecraft.client.Minecraft;
import net.minecraft.client.gui.Font;
import net.minecraft.client.gui.GuiGraphics;
import net.minecraft.network.chat.Component;
import net.minecraft.world.entity.Entity;
import net.minecraft.world.entity.LivingEntity;
import net.minecraft.world.entity.player.Player;
import net.minecraft.world.item.ItemStack;
import net.minecraftforge.api.distmarker.Dist;
import net.minecraftforge.client.event.RenderGuiEvent;
import net.minecraftforge.client.event.RenderNameTagEvent;
import net.minecraftforge.event.TickEvent;
import net.minecraftforge.event.entity.player.ItemTooltipEvent;
import net.minecraftforge.eventbus.api.SubscribeEvent;
import net.minecraftforge.fml.common.Mod;
import org.tp.tcdex.Tcdex;

import java.util.Locale;

/**
 * 光等系统的客户端表现：屏幕 HUD、物品 Tooltip、怪物名字标签。
 *
 * <p><b>光等值按 tick 缓存</b>：三个光等值的计算都要遍历装备槽并对每件匠魂装备
 * 做一次 {@code ToolStack.from(stack)}（完整 NBT 反序列化）。旧实现在
 * {@code RenderGuiEvent.Post} 里<b>每帧</b>重算三次——120 FPS 下每秒 360 次
 * 全装备 NBT 解析，且每次都会走一遍 Curios 能力查询（圣遗物光等）。
 * 现在每客户端 tick（20/s）刷新一次缓存，渲染只读缓存值。</p>
 */
@Mod.EventBusSubscriber(modid = Tcdex.MODID, bus = Mod.EventBusSubscriber.Bus.FORGE, value = Dist.CLIENT)
public final class LightLevelClientEvents {

    /** HUD 缩放与位置 */
    private static final float HUD_SCALE = 0.6f;
    private static final int HUD_X_OFFSET = 95;
    private static final int HUD_Y_OFFSET = -26;
    private static final int HUD_LINE_HEIGHT = 10;
    private static final int HUD_COLOR = 0xFFFFFF;

    /** tick 级缓存：护甲 / 武器 / 攻击光等 */
    private static int cachedArmorLight;
    private static int cachedWeaponLight;
    private static int cachedAttackLight;

    private LightLevelClientEvents() {
    }

    /** 每客户端 tick 刷新一次光等缓存（避免每帧 NBT 解析） */
    @SubscribeEvent
    public static void onClientTick(TickEvent.ClientTickEvent event) {
        if (event.phase != TickEvent.Phase.END) {
            return;
        }
        Player player = Minecraft.getInstance().player;
        if (player == null) {
            cachedArmorLight = 0;
            cachedWeaponLight = 0;
            cachedAttackLight = 0;
            return;
        }
        cachedArmorLight = LightLevelManager.getPlayerArmorLightLevel(player);
        cachedWeaponLight = LightLevelManager.getPlayerWeaponLightLevel(player);
        cachedAttackLight = LightLevelManager.getPlayerAttackLightLevel(player);
    }

    /** 屏幕右下：光等概览 */
    @SubscribeEvent
    public static void onRenderHud(RenderGuiEvent.Post event) {
        if (!LightLevelManager.isHudEnabled()) {
            return;
        }
        Minecraft mc = Minecraft.getInstance();
        if (mc.player == null || mc.options.hideGui) {
            return;
        }
        Font font = mc.font;
        GuiGraphics graphics = event.getGuiGraphics();
        var window = event.getWindow();
        int x = window.getGuiScaledWidth() / 2 + HUD_X_OFFSET;
        int y = window.getGuiScaledHeight() + HUD_Y_OFFSET;

        graphics.pose().pushPose();
        graphics.pose().translate(x, y, 0);
        graphics.pose().scale(HUD_SCALE, HUD_SCALE, 1.0f);
        graphics.drawString(font, "[TCDEX 光等]", 0, 0, HUD_COLOR);
        graphics.drawString(font, String.format(Locale.ROOT, "护甲: %d | 武器: %d",
                cachedArmorLight, cachedWeaponLight), 0, HUD_LINE_HEIGHT, HUD_COLOR);
        graphics.drawString(font, String.format(Locale.ROOT, "攻击光等: %d",
                cachedAttackLight), 0, HUD_LINE_HEIGHT * 2, HUD_COLOR);
        graphics.pose().popPose();
    }

    /** 匠魂物品 Tooltip 显示光等 */
    @SubscribeEvent
    public static void onItemTooltip(ItemTooltipEvent event) {
        ItemStack stack = event.getItemStack();
        if (LightLevelManager.isTinkersToolOrArmor(stack)) {
            event.getToolTip().add(Component.translatable("tooltip.tcdex.light_level",
                    LightLevelManager.getLightLevel(stack)));
        }
    }

    /** 怪物名字标签追加光等 */
    @SubscribeEvent
    public static void onRenderNameTag(RenderNameTagEvent event) {
        Entity entity = event.getEntity();
        if (entity instanceof LivingEntity living && !(living instanceof Player)
                && LightLevelManager.isMonster(living)) {
            event.setContent(event.getContent().copy()
                    .append(Component.literal(" [光等 " + LightLevelManager.getMonsterLightLevel(living) + "]")));
        }
    }
}
