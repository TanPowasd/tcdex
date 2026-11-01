package org.tp.tcdex.client.hud;

import net.minecraft.client.Minecraft;
import net.minecraft.client.gui.Font;
import net.minecraft.client.gui.GuiGraphics;
import net.minecraft.world.entity.player.Player;
import net.minecraftforge.client.event.RenderGuiEvent;
import org.tp.tcdex.api.chain.ChainNote;
import org.tp.tcdex.api.element.Element;
import org.tp.tcdex.api.element.Elements;
import org.tp.tcdex.client.key.TcdexKeybinds;
import org.tp.tcdex.core.config.ConfigSnapshot;
import org.tp.tcdex.state.client.ClientCombatStateCache;

import java.util.List;

/**
 * 命运2《终焉之形》风格左下角超能与棱镜超越簇（{@code ElementEnergyOverlay}）：
 * <ul>
 *   <li>左侧：45° 旋转副职业/主手元素菱形徽章（内部 1.0x 原生清晰单字徽记）；</li>
 *   <li>上排：命运2 标志性四段斜切超能条（未满呈元素青光，满额化为命运2 璀璨流金并浮现 {@code [X]} 键标）；</li>
 *   <li>下排：《终焉之形》中轴向两侧充能的「光能 / 暗影」双极棱镜超越槽（双满就绪或激活时化为棱镜粉紫脉冲并浮现 {@code [V]} 键标）。</li>
 * </ul>
 */
public final class ElementEnergyOverlay {

    private static final int SUPER_SEGMENTS = 4;
    private static final float SEG_GAP = 2.0f;
    private static final float SUPER_HEIGHT = 4.0f;
    private static final float SUPER_SKEW = 1.6f;
    private static final float PRISM_HEIGHT = 2.5f;

    private ElementEnergyOverlay() {
    }

    public static void render(RenderGuiEvent.Post event) {
        if (!ConfigSnapshot.get().hud().elementEnergyHud()) {
            return;
        }
        Minecraft mc = Minecraft.getInstance();
        Player player = mc.player;
        if (player == null || mc.options.hideGui || player.getHealth() <= 0.0f) {
            return;
        }

        GuiGraphics g = event.getGuiGraphics();
        Font font = mc.font;
        int baseX = DestinyHudStyle.clusterX();
        int baseY = DestinyHudStyle.clusterY(g.guiWidth(), g.guiHeight());

        float maxEnergy = Math.max(1.0f, ClientCombatStateCache.elementMaxEnergy());
        float superRatio = Math.max(0.0f, Math.min(1.0f, ClientCombatStateCache.elementEnergy() / maxEnergy));
        boolean superReady = superRatio >= 0.999f;

        float transLight = Math.max(0.0f, Math.min(100.0f, ClientCombatStateCache.transLight())) / 100.0f;
        float transDark = Math.max(0.0f, Math.min(100.0f, ClientCombatStateCache.transDark())) / 100.0f;
        int transActiveTicks = ClientCombatStateCache.transActiveTicks();
        boolean transReady = transActiveTicks <= 0 && transLight >= 0.999f && transDark >= 0.999f;
        boolean transActive = transActiveTicks > 0;

        Element activeElement = resolveDisplayElement();
        int elemRgb = activeElement.color() & 0x00FFFFFF;
        long nowMs = System.currentTimeMillis();
        float pulse = 0.5f + 0.5f * (float) Math.sin(nowMs * 0.012);

        g.pose().pushPose();
        g.pose().translate(0.0f, 0.0f, 260.0f);
        try {
            // 1. 左侧 45° 副职业菱形徽章
            float emblemCx = baseX + DestinyHudStyle.EMBLEM_CENTER_OFFSET_X;
            float emblemCy = baseY + 6.5f;
            if (superReady || transActive) {
                int glowColor = transActive
                        ? DestinyHudStyle.setAlpha(DestinyHudStyle.PRISM_TRANSCENDENT, 70 + Math.round(80 * pulse))
                        : DestinyHudStyle.setAlpha(DestinyHudStyle.SUPER_GOLD, 70 + Math.round(80 * pulse));
                DestinyHudStyle.fillDiamondRaw(g, emblemCx, emblemCy, 9.8f, glowColor);
            }
            int emblemBorder = superReady
                    ? DestinyHudStyle.SUPER_GOLD
                    : (transActive ? DestinyHudStyle.PRISM_TRANSCENDENT : (0xEE000000 | elemRgb));
            int emblemFill = superReady
                    ? 0xDD3A2B08
                    : (0xDD0B1019 | ((elemRgb & 0xFEFEFE) >> 2));
            DestinyHudStyle.drawDiamond(g, emblemCx, emblemCy, 8.0f, emblemFill, emblemBorder);

            String sigil = DestinyHudStyle.elementSigil(activeElement);
            int sw = font.width(sigil);
            int sigilColor = superReady ? DestinyHudStyle.SUPER_GOLD_BRIGHT : 0xFFFFFFFF;
            g.drawString(font, sigil, Math.round(emblemCx) - sw / 2, Math.round(emblemCy) - 4, sigilColor, true);

            // 2. 上排：命运2 四段斜切超能条 [X]
            float barX = baseX + DestinyHudStyle.BARS_OFFSET_X;
            float superY = baseY + 1.0f;
            float segWidth = (DestinyHudStyle.BARS_WIDTH - SEG_GAP * (SUPER_SEGMENTS - 1)) / SUPER_SEGMENTS;

            for (int i = 0; i < SUPER_SEGMENTS; i++) {
                float sx1 = barX + i * (segWidth + SEG_GAP);
                float sx2 = sx1 + segWidth;
                DestinyHudStyle.fillSkewed(g, sx1, superY, sx2, superY + SUPER_HEIGHT, SUPER_SKEW, DestinyHudStyle.SLATE_DEEP);

                float segStart = i / (float) SUPER_SEGMENTS;
                float segEnd = (i + 1) / (float) SUPER_SEGMENTS;
                if (superRatio > segStart) {
                    float localRatio = Math.min(1.0f, (superRatio - segStart) / (segEnd - segStart));
                    float fillX2 = sx1 + segWidth * localRatio;
                    int fillCol = superReady
                            ? (pulse > 0.6f ? DestinyHudStyle.SUPER_GOLD_BRIGHT : DestinyHudStyle.SUPER_GOLD)
                            : (0xFF000000 | elemRgb);
                    if (!superReady && activeElement == Elements.KINETIC) {
                        fillCol = DestinyHudStyle.SUPER_CHARGE_CYAN;
                    }
                    DestinyHudStyle.fillSkewed(g, sx1, superY, fillX2, superY + SUPER_HEIGHT, SUPER_SKEW, fillCol);
                    DestinyHudStyle.fillSkewed(g, sx1, superY, fillX2, superY + 1.0f, SUPER_SKEW * 0.25f, 0x88FFFFFF);
                }
            }

            if (superReady) {
                String burstKey = TcdexKeybinds.ELEMENT_BURST.getTranslatedKeyMessage().getString();
                DestinyHudStyle.drawKeycap(g, font, burstKey,
                        Math.round(barX + DestinyHudStyle.BARS_WIDTH + 4), Math.round(superY - 2),
                        DestinyHudStyle.SUPER_GOLD, DestinyHudStyle.SUPER_GOLD_BRIGHT);
            }

            // 3. 下排：《终焉之形》中轴双向棱镜超越槽 [V]
            float prismY = superY + SUPER_HEIGHT + 2.0f;
            float centerGap = 2.0f;
            float halfW = (DestinyHudStyle.BARS_WIDTH - centerGap) * 0.5f;
            float leftEnd = barX + halfW;
            float rightStart = leftEnd + centerGap;

            DestinyHudStyle.fillSkewed(g, barX, prismY, leftEnd, prismY + PRISM_HEIGHT, 0.8f, DestinyHudStyle.SLATE_DEEP);
            DestinyHudStyle.fillSkewed(g, rightStart, prismY, barX + DestinyHudStyle.BARS_WIDTH, prismY + PRISM_HEIGHT, 0.8f, DestinyHudStyle.SLATE_DEEP);
            // 中轴刻度白点
            g.fill(Math.round(leftEnd), Math.round(prismY), Math.round(rightStart), Math.round(prismY + PRISM_HEIGHT), 0x88CFD8DC);

            if (transActive) {
                float activeRatio = Math.min(1.0f, transActiveTicks / 200.0f);
                float span = halfW * activeRatio;
                int pCol = pulse > 0.5f ? DestinyHudStyle.PRISM_TRANSCENDENT_GLOW : DestinyHudStyle.PRISM_TRANSCENDENT;
                DestinyHudStyle.fillSkewed(g, leftEnd - span, prismY, leftEnd, prismY + PRISM_HEIGHT, 0.8f, pCol);
                DestinyHudStyle.fillSkewed(g, rightStart, prismY, rightStart + span, prismY + PRISM_HEIGHT, 0.8f, pCol);
            } else {
                if (transLight > 0.005f) {
                    float lSpan = halfW * transLight;
                    int lCol = transReady ? DestinyHudStyle.PRISM_TRANSCENDENT : DestinyHudStyle.PRISM_LIGHT;
                    DestinyHudStyle.fillSkewed(g, leftEnd - lSpan, prismY, leftEnd, prismY + PRISM_HEIGHT, 0.8f, lCol);
                }
                if (transDark > 0.005f) {
                    float dSpan = halfW * transDark;
                    int dCol = transReady ? DestinyHudStyle.PRISM_TRANSCENDENT : DestinyHudStyle.PRISM_DARK;
                    DestinyHudStyle.fillSkewed(g, rightStart, prismY, rightStart + dSpan, prismY + PRISM_HEIGHT, 0.8f, dCol);
                }
            }

            if (transReady && !superReady) {
                String transKey = TcdexKeybinds.TRANSCENDENCE.getTranslatedKeyMessage().getString();
                DestinyHudStyle.drawKeycap(g, font, transKey,
                        Math.round(barX + DestinyHudStyle.BARS_WIDTH + 4), Math.round(prismY - 3),
                        DestinyHudStyle.PRISM_TRANSCENDENT, DestinyHudStyle.PRISM_TRANSCENDENT_GLOW);
            }
        } finally {
            g.pose().popPose();
        }
    }

    private static Element resolveDisplayElement() {
        Element burst = ClientCombatStateCache.burstElement();
        if (burst != null) {
            return burst;
        }
        List<ChainNote> notes = ClientCombatStateCache.chainNotes();
        if (!notes.isEmpty()) {
            return notes.get(notes.size() - 1).element();
        }
        return LightLevelOverlay.cachedHeldElement();
    }
}
