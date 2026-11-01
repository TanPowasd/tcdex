package org.tp.tcdex.client.hud;

import net.minecraft.client.Minecraft;
import net.minecraft.client.gui.Font;
import net.minecraft.client.gui.GuiGraphics;
import net.minecraft.network.chat.Component;
import net.minecraft.world.entity.player.Player;
import net.minecraftforge.client.event.RenderGuiEvent;
import org.tp.tcdex.api.chain.ChordArchetype;
import org.tp.tcdex.api.element.Element;
import org.tp.tcdex.core.config.ConfigSnapshot;
import org.tp.tcdex.state.client.ClientCombatStateCache;
import org.tp.tcdex.state.entity.ElementStatus;

import java.util.ArrayList;
import java.util.Comparator;
import java.util.List;
import java.util.Locale;
import java.util.Map;

/**
 * 命运2 风格左侧状态反馈流（{@code PlayerBuffOverlay}）：
 * 位于左下角超能/连携技能簇正上方并自下而上堆叠（最多 6 条高优先级条目），
 * 每行采用渐隐暗色背板 + 45° 旋转命运2 菱形状态图标 + 1.0x 锐利名称 + 标志性 {@code 0:12} 计时器。
 */
public final class PlayerBuffOverlay {

    private static final int MAX_VISIBLE = 6;
    private static final int ROW_HEIGHT = 11;
    private static final int ROW_GAP = 2;

    private static final int GROUP_DEBUFF = 0;
    private static final int GROUP_KEYSTONE = 1;
    private static final int GROUP_BUFF = 2;
    private static final int GROUP_ELEMENT = 3;

    private record StatusRow(Component name, int diamondColor, int textColor, String metaText, long remainTicks, int group) {}

    private PlayerBuffOverlay() {
    }

    public static void render(RenderGuiEvent.Post event) {
        ConfigSnapshot.HudSettings hud = ConfigSnapshot.get().hud();
        if (!hud.playerBuffHud()) {
            return;
        }
        Minecraft mc = Minecraft.getInstance();
        Player player = mc.player;
        if (player == null || mc.options.hideGui || player.getHealth() <= 0.0f) {
            return;
        }

        List<StatusRow> rows = collectEntries();
        if (rows.isEmpty()) {
            return;
        }
        rows.sort(Comparator.comparingInt(StatusRow::group));
        int count = Math.min(MAX_VISIBLE, rows.size());

        GuiGraphics g = event.getGuiGraphics();
        Font font = mc.font;
        int x = DestinyHudStyle.clusterX() + hud.playerBuffHudXOffset();
        int clusterTop = DestinyHudStyle.clusterY(g.guiWidth(), g.guiHeight());
        // 避开原版聊天框底部最新消息通知带（guiHeight - 48 至 guiHeight - 70）
        int bottomRowY = Math.min(clusterTop - 32, g.guiHeight() - 80) + hud.playerBuffHudYOffset();

        g.pose().pushPose();
        g.pose().translate(0.0f, 0.0f, 255.0f);
        try {
            for (int i = 0; i < count; i++) {
                StatusRow row = rows.get(i);
                int rowY = bottomRowY - i * (ROW_HEIGHT + ROW_GAP);
                if (rowY < 24) {
                    break;
                }

                int nameW = font.width(row.name());
                int metaW = row.metaText().isEmpty() ? 0 : (5 + font.width(row.metaText()));
                int backplateW = Math.max(76, 15 + nameW + metaW + 14);

                // 1. 命运2 左实右渐隐暗色状态条背板
                DestinyHudStyle.fillHorizontalGradient(g, x, rowY, x + backplateW, rowY + ROW_HEIGHT,
                        0x92080C14, 0x00080C14);

                // 2. 45° 旋转命运2 菱形状态图标
                float cx = x + 5.5f;
                float cy = rowY + ROW_HEIGHT * 0.5f;
                int fillCol = 0xDD0B1019 | (((row.diamondColor() & 0xFEFEFE) >> 1) & 0x00FFFFFF);
                DestinyHudStyle.drawDiamond(g, cx, cy, 4.2f, fillCol, 0xFF000000 | (row.diamondColor() & 0x00FFFFFF));
                if (row.group() == GROUP_KEYSTONE) {
                    DestinyHudStyle.fillDiamondRaw(g, cx, cy, 1.6f, 0xFFFFFFFF);
                }

                // 3. 1.0x 原生清晰名称 + 命运2 0:12 倒计时
                int textX = x + 13;
                int textY = rowY + 2;
                g.drawString(font, row.name(), textX, textY, row.textColor(), true);

                if (!row.metaText().isEmpty()) {
                    boolean expiring = row.remainTicks() > 0 && row.remainTicks() <= 60;
                    int timerCol = row.group() == GROUP_DEBUFF
                            ? 0xFFFF9A9A
                            : (expiring ? 0xFFFF7A6B : 0xFF9BE8FF);
                    g.drawString(font, row.metaText(), textX + nameW + 5, textY, timerCol, true);
                }
            }
        } finally {
            g.pose().popPose();
        }
    }

    private static List<StatusRow> collectEntries() {
        List<StatusRow> list = new ArrayList<>();

        // 1. 棱镜超越激活态
        int transActive = ClientCombatStateCache.transActiveTicks();
        if (transActive > 0) {
            list.add(new StatusRow(
                    Component.translatable("hud.tcdex.transcendence"),
                    DestinyHudStyle.PRISM_TRANSCENDENT,
                    DestinyHudStyle.PRISM_TRANSCENDENT_GLOW,
                    DestinyHudStyle.formatTimer(transActive),
                    transActive,
                    GROUP_KEYSTONE
            ));
        }

        // 2. 原命交响连携余韵 Buff（统一汇入命运2 左侧状态流）
        int finaleTicks = ClientCombatStateCache.finaleTicks();
        ChordArchetype finaleArch = ClientCombatStateCache.finaleArchetype();
        if (finaleTicks > 0 && finaleArch != null) {
            list.add(new StatusRow(
                    Component.translatable(finaleArch.finaleTranslationKey()),
                    finaleArch.accentColor(),
                    0xFFF4F8FC,
                    DestinyHudStyle.formatTimer(finaleTicks),
                    finaleTicks,
                    GROUP_KEYSTONE
            ));
        }

        // 3. 急切刀锋 / 冷却
        int eagerBuff = ClientCombatStateCache.eagerBuffTicks();
        if (eagerBuff > 0) {
            list.add(new StatusRow(
                    Component.translatable("modifier.tcdex.eager_edge"),
                    DestinyHudStyle.BUFF_TEAL,
                    0xFFF2F7FC,
                    DestinyHudStyle.formatTimer(eagerBuff),
                    eagerBuff,
                    GROUP_BUFF
            ));
        }
        int eagerCd = ClientCombatStateCache.eagerCooldownTicks();
        if (eagerCd > 0) {
            list.add(new StatusRow(
                    Component.translatable("hud.tcdex.eager_cooldown"),
                    DestinyHudStyle.DEBUFF_CRIMSON,
                    0xFFFF9090,
                    DestinyHudStyle.formatTimer(eagerCd),
                    eagerCd,
                    GROUP_DEBUFF
            ));
        }

        // 4. 万般皆允（虚 / 允 / 罪业 / 连击）
        byte apMode = ClientCombatStateCache.apMode();
        float apForbidden = ClientCombatStateCache.apForbidden();
        if (apMode == 2) {
            list.add(new StatusRow(
                    Component.translatable("hud.tcdex.all_permitted.yun"),
                    DestinyHudStyle.SUPER_GOLD,
                    DestinyHudStyle.SUPER_GOLD_BRIGHT,
                    String.format(Locale.ROOT, "%.0f%%", apForbidden),
                    0,
                    GROUP_BUFF
            ));
        } else if (apMode == 1) {
            list.add(new StatusRow(
                    Component.translatable("hud.tcdex.all_permitted.xu"),
                    0xFFB14EFF,
                    0xFFEAD2FF,
                    String.format(Locale.ROOT, "%.0f%%", apForbidden),
                    0,
                    GROUP_BUFF
            ));
        }
        int apSin = ClientCombatStateCache.apSinTicks();
        if (apSin > 0) {
            list.add(new StatusRow(
                    Component.translatable("hud.tcdex.all_permitted.sin"),
                    DestinyHudStyle.DEBUFF_CRIMSON,
                    0xFFFF8888,
                    DestinyHudStyle.formatTimer(apSin),
                    apSin,
                    GROUP_DEBUFF
            ));
        }
        int apCombo = ClientCombatStateCache.apCombo();
        if (apCombo > 0) {
            list.add(new StatusRow(
                    Component.translatable("hud.tcdex.all_permitted.combo", apCombo),
                    DestinyHudStyle.SUPER_GOLD,
                    0xFFF2F7FC,
                    "",
                    0,
                    GROUP_BUFF
            ));
        }

        // 5. 虚空吞噬
        int devour = ClientCombatStateCache.devourTicks();
        if (devour > 0) {
            list.add(new StatusRow(
                    Component.translatable("effect.tcdex.devour"),
                    0xFFB455FF,
                    0xFFF2F7FC,
                    DestinyHudStyle.formatTimer(devour),
                    devour,
                    GROUP_BUFF
            ));
        }

        // 6. 激活元素共鸣
        for (String resonance : ClientCombatStateCache.resonanceNames()) {
            list.add(new StatusRow(
                    Component.literal(resonance),
                    DestinyHudStyle.BUFF_TEAL,
                    0xFFE2F1F8,
                    "",
                    0,
                    GROUP_BUFF
            ));
        }

        // 7. 玩家自身元素状态
        for (Map.Entry<Element, ElementStatus> entry : ClientCombatStateCache.playerElementStates().entrySet()) {
            Element element = entry.getKey();
            ElementStatus status = entry.getValue();
            if (status.duration() <= 0) {
                continue;
            }
            Component name = Component.translatable("modifier.tcdex.elemental.element." + element.id());
            list.add(new StatusRow(
                    name,
                    element.color(),
                    0xFFF2F7FC,
                    DestinyHudStyle.formatTimer(status.duration()),
                    status.duration(),
                    GROUP_ELEMENT
            ));
        }

        return list;
    }
}
