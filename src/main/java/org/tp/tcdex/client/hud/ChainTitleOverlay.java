package org.tp.tcdex.client.hud;

import net.minecraft.client.Minecraft;
import net.minecraft.client.gui.Font;
import net.minecraft.client.gui.GuiGraphics;
import net.minecraftforge.client.event.RenderGuiEvent;
import org.tp.tcdex.core.config.ConfigSnapshot;
import org.tp.tcdex.network.packet.ChainFeedbackPacket;
import org.tp.tcdex.state.client.ClientCombatStateCache;

import java.util.List;

/**
 * 命运2 风格战术横幅通知 HUD（{@code ChainTitleOverlay}）：
 * 采用命运2 突袭/棱镜里程碑横幅样式——两侧横向展开 1px 金属细光轨与菱形锚点，
 * 衬以平滑渐隐暗色丝带并以 1.0x 原生清晰像素呈现和弦、曲目与终结技反馈。
 */
public final class ChainTitleOverlay {

    private static final long LIFETIME_MS = 1850L;
    private static final long ENTER_MS = 160L;
    private static final long FADE_MS = 400L;
    private static final int STACK_GAP = 15;

    private ChainTitleOverlay() {
    }

    public static void render(RenderGuiEvent.Post event) {
        if (!ConfigSnapshot.get().hud().chainTitleHud()) {
            return;
        }
        Minecraft mc = Minecraft.getInstance();
        if (mc.player == null || mc.options.hideGui) {
            return;
        }

        long now = System.currentTimeMillis();
        List<ClientCombatStateCache.ChainTitlePopup> snapshot =
                ClientCombatStateCache.snapshotActiveTitles(now, LIFETIME_MS);
        if (snapshot.isEmpty()) {
            return;
        }

        GuiGraphics g = event.getGuiGraphics();
        Font font = mc.font;
        int centerX = g.guiWidth() / 2;
        int baseY = Math.max(36, (int) (g.guiHeight() * 0.19));

        g.pose().pushPose();
        g.pose().translate(0.0f, 0.0f, 260.0f);
        try {
            int index = 0;
            for (ClientCombatStateCache.ChainTitlePopup title : snapshot) {
                float age = now - title.bornMs();
                float expand;
                float alpha;
                if (age < ENTER_MS) {
                    float t = age / (float) ENTER_MS;
                    expand = 1.0f - (1.0f - t) * (1.0f - t);
                    alpha = Math.min(1.0f, t * 1.4f);
                } else {
                    expand = 1.0f;
                    float remain = LIFETIME_MS - age;
                    alpha = remain < FADE_MS ? Math.max(0.0f, remain / (float) FADE_MS) : 1.0f;
                }
                if (alpha <= 0.02f) {
                    continue;
                }

                int y = baseY + index * STACK_GAP;
                int rgb = title.color() & 0x00FFFFFF;
                int textW = font.width(title.text());
                boolean minor = title.kind() == ChainFeedbackPacket.KIND_VARIATION;

                // 1. 命运2 中央渐隐暗色丝带背板
                float halfRibbon = (textW * 0.5f + (minor ? 20.0f : 34.0f)) * (0.4f + 0.6f * expand);
                int ribbonArgb = DestinyHudStyle.setAlpha(0x080C14, Math.round((minor ? 110 : 155) * alpha));
                DestinyHudStyle.drawCenterFadeRibbon(g, centerX, y - 2.0f, y + 10.0f, halfRibbon, ribbonArgb);

                // 2. 两侧横向展开光轨与命运2 菱形锚点
                if (!minor) {
                    float innerGap = textW * 0.5f + 8.0f;
                    float lineLen = 18.0f * expand;
                    int lineArgb = DestinyHudStyle.setAlpha(rgb, Math.round(190 * alpha));
                    int zeroLine = lineArgb & 0x00FFFFFF;
                    DestinyHudStyle.fillHorizontalGradient(g,
                            centerX - innerGap - lineLen, y + 3.5f, centerX - innerGap, y + 4.5f, zeroLine, lineArgb);
                    DestinyHudStyle.fillHorizontalGradient(g,
                            centerX + innerGap, y + 3.5f, centerX + innerGap + lineLen, y + 4.5f, lineArgb, zeroLine);

                    int diamondCol = DestinyHudStyle.setAlpha(rgb, Math.round(235 * alpha));
                    DestinyHudStyle.fillDiamondRaw(g, centerX - innerGap + 2.5f, y + 4.0f, 2.0f, diamondCol);
                    DestinyHudStyle.fillDiamondRaw(g, centerX + innerGap - 2.5f, y + 4.0f, 2.0f, diamondCol);
                }

                // 3. 1.0x 原生像素清晰文本
                int textArgb = DestinyHudStyle.setAlpha(rgb, Math.round(255 * alpha));
                g.drawCenteredString(font, title.text(), centerX, y, textArgb);
                index++;
            }
        } finally {
            g.pose().popPose();
        }
    }
}
