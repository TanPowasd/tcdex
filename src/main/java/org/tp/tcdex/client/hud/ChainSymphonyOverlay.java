package org.tp.tcdex.client.hud;

import net.minecraft.client.Minecraft;
import net.minecraft.client.gui.Font;
import net.minecraft.client.gui.GuiGraphics;
import net.minecraft.locale.Language;
import net.minecraft.network.chat.Component;
import net.minecraftforge.client.event.RenderGuiEvent;
import org.tp.tcdex.api.chain.ChainNote;
import org.tp.tcdex.api.chain.ChordArchetype;
import org.tp.tcdex.api.chain.ChordDescriptor;
import org.tp.tcdex.client.key.TcdexKeybinds;
import org.tp.tcdex.core.config.ConfigSnapshot;
import org.tp.tcdex.domain.chain.ChordAnalyzer;
import org.tp.tcdex.state.client.ClientCombatStateCache;

import javax.annotation.Nullable;
import java.util.List;
import java.util.Locale;

/**
 * 命运2《终焉之形》风格左下角四格战术连携技能簇（{@code ChainSymphonyOverlay}）：
 * 紧贴超能条与棱镜超越双槽正下方，以四枚命运2 战术方格承载单人独奏 / 火力战队合奏音符，
 * 空槽内置命运2 标志性「自底向上充能扫描线」表现协奏充能进度，底部配以 {@code [C]} 战术键帽提示。
 */
public final class ChainSymphonyOverlay {

    private static final int SLOT_COUNT = 4;
    private static final int SLOT_WIDTH = 17;
    private static final int SLOT_HEIGHT = 12;
    private static final int SLOT_GAP = 2;
    private static final int TOTAL_SLOTS_WIDTH = SLOT_COUNT * SLOT_WIDTH + (SLOT_COUNT - 1) * SLOT_GAP;
    private static final long FLASH_DURATION_MS = 320L;

    private ChainSymphonyOverlay() {
    }

    public static void render(RenderGuiEvent.Post event) {
        ConfigSnapshot.HudSettings hudCfg = ConfigSnapshot.get().hud();
        if (!hudCfg.chainSymphonyHud()) {
            return;
        }
        Minecraft mc = Minecraft.getInstance();
        if (mc.player == null || mc.options.hideGui || mc.player.getHealth() <= 0.0f) {
            return;
        }

        List<ChainNote> notes = ClientCombatStateCache.chainNotes();
        float concerto = ClientCombatStateCache.concerto();
        int cooldown = ClientCombatStateCache.chainCooldown();
        int finaleTicks = ClientCombatStateCache.finaleTicks();
        ChordArchetype finaleArchetype = ClientCombatStateCache.finaleArchetype();
        boolean canRelaySupport = ClientCombatStateCache.canRelaySupport();
        boolean coop = ClientCombatStateCache.coopMode();
        boolean swapWindow = ClientCombatStateCache.swapWindowActive();
        int cadenzaTicks = ClientCombatStateCache.cadenzaTicks();
        int brokenId = ClientCombatStateCache.focusBrokenEntityId();

        boolean idle = notes.isEmpty() && concerto <= 0.01f && cooldown <= 0 && !canRelaySupport && !coop;
        if (idle && !hudCfg.elementEnergyHud() && finaleTicks <= 0) {
            return;
        }

        GuiGraphics g = event.getGuiGraphics();
        Font font = mc.font;
        int clusterX = DestinyHudStyle.clusterX();
        int clusterY = DestinyHudStyle.clusterY(g.guiWidth(), g.guiHeight());
        int slotBaseX = clusterX + DestinyHudStyle.BARS_OFFSET_X;
        int slotY = clusterY + (hudCfg.elementEnergyHud() ? 12 : 2);

        float ambientAlpha = idle ? 0.42f : 1.0f;
        long nowMs = System.currentTimeMillis();
        float pulse = 0.5f + 0.5f * (float) Math.sin(nowMs * 0.013);
        boolean minimal = hudCfg.chainHudMinimal();

        g.pose().pushPose();
        g.pose().translate(0.0f, 0.0f, 260.0f);
        try {
            // 1. 满谱黄金华彩（Cadenza）倒计时细光轨
            if (cadenzaTicks > 0) {
                float cadenzaRatio = Math.min(1.0f, cadenzaTicks / (float) ConfigSnapshot.get().chain().cadenzaWindowTicks());
                int cadW = Math.round(TOTAL_SLOTS_WIDTH * cadenzaRatio);
                g.fill(slotBaseX, slotY - 2, slotBaseX + TOTAL_SLOTS_WIDTH, slotY - 1, 0x66080B12);
                if (cadW > 0) {
                    g.fill(slotBaseX, slotY - 2, slotBaseX + cadW, slotY - 1, DestinyHudStyle.SUPER_GOLD_BRIGHT);
                }
            }

            // 2. 四枚命运2 战术技能方槽
            for (int i = 0; i < SLOT_COUNT; i++) {
                int sx = slotBaseX + i * (SLOT_WIDTH + SLOT_GAP);
                int sy = slotY;

                if (i < notes.size()) {
                    ChainNote note = notes.get(i);
                    int rgb = note.element().color() & 0x00FFFFFF;
                    long flashAge = nowMs - ClientCombatStateCache.getSlotFlashStartMs(i);
                    boolean flashing = flashAge >= 0 && flashAge < FLASH_DURATION_MS;

                    g.fill(sx, sy, sx + SLOT_WIDTH, sy + SLOT_HEIGHT, DestinyHudStyle.SLATE_DEEP);
                    g.fill(sx + 1, sy + 1, sx + SLOT_WIDTH - 1, sy + SLOT_HEIGHT - 1, 0x58000000 | rgb);
                    // 底部 2px 命运2 饱和元素能量底座
                    g.fill(sx + 1, sy + SLOT_HEIGHT - 2, sx + SLOT_WIDTH - 1, sy + SLOT_HEIGHT - 1, 0xEE000000 | rgb);

                    int border = flashing ? 0xFFFFFFFF
                            : (cadenzaTicks > 0 ? DestinyHudStyle.SUPER_GOLD : (0xEE000000 | rgb));
                    DestinyHudStyle.drawBorder(g, sx, sy, SLOT_WIDTH, SLOT_HEIGHT, border);

                    // 高光变奏音符（切武/反应/破盾/接力）顶部菱形金星标记
                    if (note.isHighlighted()) {
                        DestinyHudStyle.fillDiamondRaw(g, sx + SLOT_WIDTH * 0.5f, sy + 0.5f, 2.2f, DestinyHudStyle.SUPER_GOLD_BRIGHT);
                    }

                    // 1.0x 原生像素锐度单字徽记
                    String sigil = DestinyHudStyle.elementSigil(note.element());
                    int sw = font.width(sigil);
                    g.drawString(font, sigil, sx + (SLOT_WIDTH - sw) / 2, sy + 2, 0xFFFFFFFF, true);

                    // 火力战队队友署名微标
                    if (coop && !note.contributorTag().isEmpty()) {
                        g.pose().pushPose();
                        g.pose().translate(sx + SLOT_WIDTH * 0.5f, sy + SLOT_HEIGHT + 1.0f, 0.0f);
                        g.pose().scale(0.55f, 0.55f, 1.0f);
                        g.drawCenteredString(font, note.contributorTag(), 0, 0, 0xFFE6C8FF);
                        g.pose().popPose();
                    }
                } else {
                    boolean nextSwapSlot = !coop && swapWindow && i == notes.size();
                    int emptyBg = DestinyHudStyle.withAlpha(DestinyHudStyle.SLATE_DEEP, ambientAlpha);
                    int emptyBorder = nextSwapSlot
                            ? DestinyHudStyle.setAlpha(DestinyHudStyle.SUPER_GOLD, 180 + Math.round(75 * pulse))
                            : DestinyHudStyle.withAlpha(coop ? 0x887C58B6 : DestinyHudStyle.BORDER_STEEL, ambientAlpha);
                    g.fill(sx, sy, sx + SLOT_WIDTH, sy + SLOT_HEIGHT, emptyBg);

                    // 命运2 经典「自底向上充能扫描线」：显示在下一枚待刻槽位内
                    if (i == notes.size() && (concerto > 0.01f || cooldown > 0)) {
                        float fillRatio = cooldown > 0
                                ? Math.max(0.0f, 1.0f - cooldown / (float) ConfigSnapshot.get().chain().baseCooldownTicks())
                                : Math.min(1.0f, concerto / 100.0f);
                        int innerH = SLOT_HEIGHT - 2;
                        int wipeH = Math.round(innerH * fillRatio);
                        if (wipeH > 0) {
                            int wipeTop = sy + SLOT_HEIGHT - 1 - wipeH;
                            int wipeColor = cooldown > 0 ? 0x4488A0B8 : (coop ? 0x55B86BFF : 0x555CE1E6);
                            int lineColor = cooldown > 0 ? 0x99B0C4D8 : (coop ? 0xFFD99BFF : 0xFF8BE9FD);
                            g.fill(sx + 1, wipeTop, sx + SLOT_WIDTH - 1, sy + SLOT_HEIGHT - 1, wipeColor);
                            g.fill(sx + 1, wipeTop, sx + SLOT_WIDTH - 1, wipeTop + 1, lineColor);
                        }
                    }

                    DestinyHudStyle.drawBorder(g, sx, sy, SLOT_WIDTH, SLOT_HEIGHT, emptyBorder);
                }
            }

            // 3. 火力战队人数徽标（置于四槽右侧，彻底避开原版聊天框区域）
            if (!minimal && coop) {
                int badgeX = slotBaseX + TOTAL_SLOTS_WIDTH + 5;
                int badgeY = slotY + 2;
                DestinyHudStyle.drawDiamond(g, badgeX + 2.5f, badgeY + 4.0f, 2.8f, 0xFFD99BFF, 0xFFFFFFFF);
                g.drawString(font, "×" + ClientCombatStateCache.coopParticipants(),
                        badgeX + 6, badgeY, 0xFFE5B8FF, true);
            }

            if (idle) {
                return;
            }

            // 4. 底部命运2 [C] 战术按键提示行（全程 1.0x 原生清晰文本）
            ChordDescriptor preview = notes.size() >= 2 ? ChordAnalyzer.analyze(notes, cadenzaTicks > 0) : null;
            String keyName = TcdexKeybinds.CHAIN_ACTION.getTranslatedKeyMessage().getString();
            int calloutY = slotY + SLOT_HEIGHT + (coop ? 6 : 2);
            renderTacticalCallout(g, font, slotBaseX, calloutY, coop, swapWindow, minimal, notes, cooldown, brokenId, canRelaySupport, preview, keyName, pulse);

            // 5. 若用户关闭了左侧 PlayerBuffOverlay，兜底在此处展示余韵计时
            if (!hudCfg.playerBuffHud() && finaleTicks > 0 && finaleArchetype != null) {
                Component fallback = Component.translatable(finaleArchetype.finaleTranslationKey())
                        .append(" " + DestinyHudStyle.formatTimer(finaleTicks));
                g.drawString(font, fallback, slotBaseX, clusterY - 10, finaleArchetype.accentColor(), true);
            }
        } finally {
            g.pose().popPose();
        }
    }

    private static void renderTacticalCallout(
            GuiGraphics g,
            Font font,
            int x,
            int y,
            boolean coop,
            boolean swapWindow,
            boolean minimal,
            List<ChainNote> notes,
            int cooldown,
            int brokenId,
            boolean canRelaySupport,
            @Nullable ChordDescriptor preview,
            String keyName,
            float pulse
    ) {
        if (brokenId >= 0 && !notes.isEmpty() && cooldown <= 0) {
            int col = DestinyHudStyle.setAlpha(0xFFFF6B5B, 210 + Math.round(45 * pulse));
            int kw = DestinyHudStyle.drawKeycap(g, font, keyName, x, y - 1, col, 0xFFFFFFFF);
            Component label = Component.translatable("hud.tcdex.d2.finisher_tag");
            g.drawString(font, label, x + kw + 3, y + 1, col, true);
            return;
        }
        if (coop && canRelaySupport) {
            int col = DestinyHudStyle.setAlpha(0xFF7CF5FF, 210 + Math.round(45 * pulse));
            int kw = DestinyHudStyle.drawKeycap(g, font, keyName, x, y - 1, col, 0xFFFFFFFF);
            Component label = Component.translatable("hud.tcdex.chain.coop_relay");
            g.drawString(font, label, x + kw + 3, y + 1, col, true);
            return;
        }
        if (cooldown > 0) {
            Component cd = Component.translatable("hud.tcdex.chain.cooldown",
                    String.format(Locale.ROOT, "%.1f", cooldown / 20.0f));
            g.drawString(font, cd, x, y + 1, 0xFFAAD4E6, true);
            return;
        }
        boolean canRelease = coop ? notes.size() >= SLOT_COUNT : notes.size() >= 2;
        if (canRelease && preview != null) {
            int baseRgb = notes.size() >= SLOT_COUNT ? DestinyHudStyle.SUPER_GOLD : preview.archetype().accentColor();
            int col = DestinyHudStyle.setAlpha(baseRgb, 215 + Math.round(40 * pulse));
            int kw = DestinyHudStyle.drawKeycap(g, font, keyName, x, y - 1, col, 0xFFFFFFFF);
            Component chordText = shortChordName(preview.archetype())
                    .copy()
                    .append(String.format(Locale.ROOT, " ×%.1f", preview.totalMultiplier()));
            g.drawString(font, chordText, x + kw + 3, y + 1, col, true);
        } else if (!coop && swapWindow && !minimal && notes.size() == 1) {
            Component swap = Component.translatable("hud.tcdex.chain.swap_badge");
            g.drawString(font, swap, x, y + 1, DestinyHudStyle.SUPER_GOLD_BRIGHT, true);
        } else if (!minimal && preview != null) {
            Component chordText = shortChordName(preview.archetype())
                    .copy()
                    .append(String.format(Locale.ROOT, " ×%.1f", preview.totalMultiplier()));
            g.drawString(font, chordText, x, y + 1, preview.archetype().accentColor(), true);
        }
    }

    private static Component shortChordName(ChordArchetype archetype) {
        String shortKey = "chord.tcdex.short." + archetype.id();
        if (Language.getInstance().has(shortKey)) {
            return Component.translatable(shortKey);
        }
        return Component.translatable(archetype.chordTranslationKey());
    }
}
