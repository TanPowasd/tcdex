package org.tp.tcdex.client.hud;

import net.minecraft.client.Minecraft;
import net.minecraft.client.gui.Font;
import net.minecraft.client.gui.GuiGraphics;
import net.minecraft.network.chat.Component;
import net.minecraft.world.entity.player.Player;
import net.minecraft.world.item.ItemStack;
import net.minecraftforge.client.event.RenderGuiEvent;
import org.tp.tcdex.api.element.Element;
import org.tp.tcdex.api.element.Elements;
import org.tp.tcdex.api.spi.ToolBridge;
import org.tp.tcdex.core.config.ConfigSnapshot;
import org.tp.tcdex.domain.light.EquipmentLightEvaluator;

/**
 * 命运2 风格右下角光等徽标与主手武器元素槽位面板（{@code LightLevelOverlay}）。
 * <p>
 * 每客户端 tick 刷新一次光等与主手武器元素缓存（零渲染帧 NBT 解析开销）：
 * 上排展示命运2 标志性金色四角菱形光等徽章与护甲/武器光等；
 * 下排展示带左侧纵向元素色带的命运2 武器槽位卡，切枪时实时切换色带与武器名。
 */
public final class LightLevelOverlay {

    private static final int CARD_WIDTH = 90;
    private static final int WEAPON_BOX_HEIGHT = 13;

    private static int cachedArmorLight;
    private static int cachedWeaponLight;
    private static int cachedAttackLight;
    private static Element cachedWeaponElement = Elements.KINETIC;
    private static String cachedWeaponName = "";
    private static boolean cachedEmptyHand = true;

    private LightLevelOverlay() {
    }

    public static Element cachedHeldElement() {
        return cachedWeaponElement != null ? cachedWeaponElement : Elements.KINETIC;
    }

    public static int cachedAttackLight() {
        return cachedAttackLight;
    }

    public static void tick() {
        Player player = Minecraft.getInstance().player;
        if (player == null) {
            cachedArmorLight = 0;
            cachedWeaponLight = 0;
            cachedAttackLight = 0;
            cachedWeaponElement = Elements.KINETIC;
            cachedWeaponName = "";
            cachedEmptyHand = true;
            return;
        }
        cachedArmorLight = EquipmentLightEvaluator.getPlayerArmorLightLevel(player);
        cachedWeaponLight = EquipmentLightEvaluator.getPlayerWeaponLightLevel(player);
        cachedAttackLight = EquipmentLightEvaluator.getPlayerAttackLightLevel(player);

        ItemStack main = player.getMainHandItem();
        if (main.isEmpty()) {
            cachedEmptyHand = true;
            cachedWeaponElement = Elements.KINETIC;
            cachedWeaponName = Component.translatable("hud.tcdex.d2.unarmed").getString();
        } else {
            cachedEmptyHand = false;
            Element el = ToolBridge.isActive() ? ToolBridge.get().getWeaponElement(main) : null;
            cachedWeaponElement = el != null ? el : Elements.KINETIC;
            cachedWeaponName = main.getHoverName().getString();
        }
    }

    public static void render(RenderGuiEvent.Post event) {
        if (!ConfigSnapshot.get().hud().showLightHud()) {
            return;
        }
        Minecraft mc = Minecraft.getInstance();
        if (mc.player == null || mc.options.hideGui || mc.player.getHealth() <= 0.0f) {
            return;
        }

        GuiGraphics g = event.getGuiGraphics();
        Font font = mc.font;
        int guiW = g.guiWidth();
        int guiH = g.guiHeight();
        int hotbarRight = guiW / 2 + 91;

        int baseX = guiW - CARD_WIDTH - 8;
        int baseY = baseX > hotbarRight + 4 ? guiH - 30 : guiH - 60;

        g.pose().pushPose();
        g.pose().translate(0.0f, 0.0f, 250.0f);
        try {
            // 1. 上排：命运2 金色菱形光等徽章 + 综合光等 + 护甲/武器细分
            float diamondCx = baseX + 5.0f;
            float diamondCy = baseY + 4.5f;
            DestinyHudStyle.drawDiamond(g, diamondCx, diamondCy, 4.4f, DestinyHudStyle.POWER_GOLD, 0xFFFFFFFF);
            DestinyHudStyle.fillDiamondRaw(g, diamondCx, diamondCy, 1.5f, 0xFFFFFFFF);

            String powerStr = Integer.toString(cachedAttackLight);
            g.drawString(font, powerStr, baseX + 12, baseY + 1, DestinyHudStyle.POWER_GOLD, true);

            Component subInfo = Component.translatable("hud.tcdex.d2.armor_weapon", cachedArmorLight, cachedWeaponLight);
            int powerEnd = baseX + 12 + font.width(powerStr) + 4;
            int availSubW = baseX + CARD_WIDTH - powerEnd;
            int subW = font.width(subInfo);
            if (subW <= availSubW) {
                g.drawString(font, subInfo, baseX + CARD_WIDTH - subW, baseY + 1, 0xFFB8C7D6, true);
            } else {
                float scale = Math.max(0.65f, availSubW / (float) Math.max(1, subW));
                g.pose().pushPose();
                g.pose().translate(baseX + CARD_WIDTH - subW * scale, baseY + 2.0f, 0.0f);
                g.pose().scale(scale, scale, 1.0f);
                g.drawString(font, subInfo, 0, 0, 0xFFB8C7D6, true);
                g.pose().popPose();
            }

            // 2. 下排：命运2 主手武器元素槽位卡（左侧 3px 元素色条 + 元素单字 + 武器名称）
            int cardY = baseY + 11;
            Element elem = cachedHeldElement();
            int elemColor = cachedEmptyHand
                    ? 0xFF788898
                    : (elem == Elements.KINETIC ? 0xFFE8EEF5 : (0xFF000000 | (elem.color() & 0x00FFFFFF)));

            g.fill(baseX, cardY, baseX + CARD_WIDTH, cardY + WEAPON_BOX_HEIGHT, DestinyHudStyle.SLATE_DEEP);
            DestinyHudStyle.drawBorder(g, baseX, cardY, CARD_WIDTH, WEAPON_BOX_HEIGHT, DestinyHudStyle.BORDER_STEEL);
            // 左侧 3px 命运2 纵向武器元素色带
            g.fill(baseX, cardY, baseX + 3, cardY + WEAPON_BOX_HEIGHT, elemColor);

            int textX = baseX + 6;
            if (!cachedEmptyHand) {
                String sigil = DestinyHudStyle.elementSigil(elem);
                g.drawString(font, sigil, textX, cardY + 3, elemColor, true);
                textX += font.width(sigil) + 3;
                g.fill(textX - 2, cardY + 3, textX - 1, cardY + WEAPON_BOX_HEIGHT - 3, 0x558899AA);
            }

            int maxNameW = Math.max(16, baseX + CARD_WIDTH - 4 - textX);
            String trimmedName = font.plainSubstrByWidth(cachedWeaponName, maxNameW);
            int nameColor = cachedEmptyHand ? 0xFF90A0B0 : 0xFFF2F7FC;
            g.drawString(font, trimmedName, textX, cardY + 3, nameColor, true);
        } finally {
            g.pose().popPose();
        }
    }
}
