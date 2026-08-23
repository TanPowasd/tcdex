package org.tp.tcdex.hud;

import net.minecraft.client.Minecraft;
import net.minecraft.client.gui.Font;
import net.minecraft.client.gui.GuiGraphics;
import net.minecraft.network.chat.Component;
import net.minecraft.world.entity.player.Player;
import net.minecraftforge.api.distmarker.Dist;
import net.minecraftforge.client.event.RenderGuiEvent;
import net.minecraftforge.eventbus.api.SubscribeEvent;
import net.minecraftforge.fml.common.Mod;
import org.tp.tcdex.Config;
import org.tp.tcdex.Tcdex;
import org.tp.tcdex.element.Element;
import org.tp.tcdex.modifier.elemental.ElementStatus;

import java.util.ArrayList;
import java.util.List;
import java.util.Locale;
import java.util.Map;
import java.util.HashMap;

/**
 * 命运2 风格 Buff HUD：屏幕左上角垂直列出本 mod 的增益/减益状态。
 *
 * <p>每项 = 图标色块 + 名称 + 剩余时间；增益白色/绿色、减益红色、中性黄色。
 * 所有数据由 {@link org.tp.tcdex.network.PlayerStateSyncPacket} 从服务端同步
 * （persistentData / 工具 NBT 客户端不可实时读取）。</p>
 */
@Mod.EventBusSubscriber(modid = Tcdex.MODID, bus = Mod.EventBusSubscriber.Bus.FORGE, value = Dist.CLIENT)
public class TcdexBuffHud {

    // ===== 网络同步缓存（PlayerStateSyncPacket 更新） =====

    /** 急切刀锋剩余 tick */
    private static int eagerBuffTicks;
    /** 急切冷却剩余 tick */
    private static int eagerCooldownTicks;
    /** 万般皆允形态：0=无 1=虚 2=允 */
    private static byte apMode;
    private static float apForbidden;
    private static int apSinTicks;
    private static int apCombo;
    /** 吞噬 buff 剩余 tick */
    private static int devourTicks;
    /** 超越：光之能量 / 暗之能量 / 激活剩余 tick（玩家基础机制） */
    private static float transLight;
    private static float transDark;
    private static int transActiveTicks;
    /** 玩家元素状态 */
    private static final Map<Element, ElementStatus> ELEMENT_STATES = new HashMap<>();

    /** 当前激活的元素共鸣名称（服务端同步） */
    private static final List<String> RESONANCE_NAMES = new ArrayList<>();

    /** 整体缩放（图标 + 文字一起缩小） */
    private static final float SCALE = 0.7f;
    /** 图标色块尺寸 */
    private static final int ENTRY_ICON = 10;
    private static final int ENTRY_GAP = 2;
    private static final int ENTRY_HEIGHT = ENTRY_ICON + ENTRY_GAP;

    /** Buff 分组：0 增益 / 1 减益 / 2 元素状态 / 3 状态充能 */
    private static final int GROUP_BUFF = 0;
    private static final int GROUP_DEBUFF = 1;
    private static final int GROUP_ELEMENT = 2;
    private static final int GROUP_CHARGE = 3;

    private TcdexBuffHud() {
    }

    /** 网络包同步入口 */
    public static void syncAll(int eagerBuff, int eagerCooldown,
                               byte mode, float forbidden, int sinTicks, int combo,
                               int devour,
                               float light, float dark, int transActive,
                               Map<Element, ElementStatus> elementStates) {
        eagerBuffTicks = eagerBuff;
        eagerCooldownTicks = eagerCooldown;
        apMode = mode;
        apForbidden = forbidden;
        apSinTicks = sinTicks;
        apCombo = combo;
        devourTicks = devour;
        transLight = light;
        transDark = dark;
        transActiveTicks = transActive;
        ELEMENT_STATES.clear();
        ELEMENT_STATES.putAll(elementStates);
    }

    /** 同步当前激活的元素共鸣 */
    public static void syncResonances(java.util.List<String> resonanceNames) {
        RESONANCE_NAMES.clear();
        if (resonanceNames != null) {
            RESONANCE_NAMES.addAll(resonanceNames);
        }
    }

    /** 一条 HUD 状态 */
    private record BuffEntry(Component name, int color, String timeText, int group) {
    }

    @SubscribeEvent
    public static void onRenderHud(RenderGuiEvent.Post event) {
        if (!Config.playerBuffHud) {
            return;
        }
        Minecraft mc = Minecraft.getInstance();
        if (mc.player == null || mc.options.hideGui) {
            return;
        }
        Player player = mc.player;
        if (player.getHealth() <= 0) {
            return;
        }

        List<BuffEntry> entries = collectEntries();
        if (entries.isEmpty()) {
            return;
        }

        GuiGraphics graphics = event.getGuiGraphics();
        Font font = mc.font;

        // 命运2 风格：按 Buff/Debuff/元素状态分组排列
        entries.sort(java.util.Comparator.comparingInt(BuffEntry::group));

        // 左边缘贴边，垂直居中（整体随条目数居中），支持位置微调
        int x = 2 + Config.playerBuffHudXOffset;
        int totalHeight = entries.size() * ENTRY_HEIGHT + (Math.max(0, entries.size() - 1) / 2) * 3;
        int yStart = (event.getWindow().getGuiScaledHeight() - totalHeight) / 2 + Config.playerBuffHudYOffset;

        graphics.pose().pushPose();
        graphics.pose().translate(x, yStart, 0);
        graphics.pose().scale(SCALE, SCALE, 1.0f);
        int y = 0;
        int textOffset = (ENTRY_ICON - 8) / 2; // 文字垂直居中于图标
        int lastGroup = -1;

        for (BuffEntry entry : entries) {
            if (lastGroup >= 0 && lastGroup != entry.group()) {
                y += 3;
            }
            lastGroup = entry.group();
            // 图标色块（深色描边 + 状态色填充）
            graphics.fill(0, y, ENTRY_ICON, y + ENTRY_ICON, 0xCC000000 | (entry.color() & 0xFFFFFF));
            graphics.fill(2, y + 2, ENTRY_ICON - 2, y + ENTRY_ICON - 2, entry.color());
            // 名称
            graphics.drawString(font, entry.name(), ENTRY_ICON + 3, y + textOffset, entry.color());
            // 剩余时间（名称右侧）
            if (!entry.timeText().isEmpty()) {
                graphics.drawString(font, entry.timeText(), ENTRY_ICON + 3 + font.width(entry.name()) + 5, y + textOffset, 0xFFFFFFFF);
            }
            y += ENTRY_HEIGHT;
        }
        graphics.pose().popPose();
    }

    /** 从网络缓存收集当前应显示的 buff 列表 */
    private static List<BuffEntry> collectEntries() {
        List<BuffEntry> entries = new ArrayList<>();

        // ===== 急切刀锋 =====
        if (eagerBuffTicks > 0) {
            entries.add(new BuffEntry(Component.translatable("modifier.tcdex.eager_edge"),
                    0xFFFFFFFF, secondsText(eagerBuffTicks), GROUP_BUFF));
        }
        if (eagerCooldownTicks > 0) {
            entries.add(new BuffEntry(Component.translatable("hud.tcdex.eager_cooldown"),
                    0xFFFF5A5A, secondsText(eagerCooldownTicks), GROUP_DEBUFF));
        }

        // ===== 万般皆允 =====
        if (apMode == 2) {
            entries.add(new BuffEntry(Component.translatable("hud.tcdex.all_permitted.yun"),
                    0xFFE8C14C, String.format(Locale.ROOT, "禁忌 %.0f/100", apForbidden), GROUP_BUFF));
        } else if (apMode == 1) {
            entries.add(new BuffEntry(Component.translatable("hud.tcdex.all_permitted.xu"),
                    0xFFB14EFF, String.format(Locale.ROOT, "禁忌 %.0f/100", apForbidden), GROUP_BUFF));
        }
        if (apSinTicks > 0) {
            entries.add(new BuffEntry(Component.translatable("hud.tcdex.all_permitted.sin"),
                    0xFFFF5A5A, secondsText(apSinTicks), GROUP_DEBUFF));
        }
        if (apCombo > 0) {
            entries.add(new BuffEntry(Component.translatable("hud.tcdex.all_permitted.combo", apCombo),
                    0xFFFFFF40, "", GROUP_BUFF));
        }

        // ===== 吞噬（Devour，虚空元素色） =====
        if (devourTicks > 0) {
            entries.add(new BuffEntry(Component.translatable("effect.tcdex.devour"),
                    0xFF9B59B6, secondsText(devourTicks), GROUP_BUFF));
        }

        // ===== 超越（玩家基础机制，光暗双能量槽） =====
        if (transActiveTicks > 0) {
            // 激活中：金色爆发
            entries.add(new BuffEntry(Component.translatable("hud.tcdex.transcendence"),
                    0xFFE8C14C, secondsText(transActiveTicks), GROUP_BUFF));
        } else if (transLight >= 100.0f && transDark >= 100.0f) {
            // 双满未激活：就绪提示
            entries.add(new BuffEntry(Component.translatable("hud.tcdex.transcendence.ready"),
                    0xFFFFFF40, "", GROUP_BUFF));
        } else if (transLight > 0 || transDark > 0) {
            // 充能中：光/暗双槽（光=金色，暗=紫色）；沉浸模式隐藏被动充能行
            if (!Config.playerBuffHudImmersive) {
                entries.add(new BuffEntry(Component.translatable("hud.tcdex.transcendence.charge",
                                (int) transLight, (int) transDark),
                        0xFF9BD9FF, "", GROUP_CHARGE));
            }
        }

        // ===== 元素共鸣 =====
        for (String resonance : RESONANCE_NAMES) {
            entries.add(new BuffEntry(Component.literal("共鸣·" + resonance),
                    0xFFB455FF, "", GROUP_BUFF));
        }

        // ===== 玩家元素状态 =====
        for (Map.Entry<Element, ElementStatus> entry : ELEMENT_STATES.entrySet()) {
            Element element = entry.getKey();
            ElementStatus status = entry.getValue();
            if (status.duration <= 0) {
                continue;
            }
            Component name = Component.translatable("modifier.tcdex.elemental.element." + element.getId());
            entries.add(new BuffEntry(name, element.getColor(), secondsText(status.duration), GROUP_ELEMENT));
        }

        // ===== 连携状态（v2.1：全部由 ChainTimelineHud 呈现——时间轴/溢出条/增益冷却字） =====

        return entries;
    }

    /** tick → "Xs"（向上取整秒） */
    private static String secondsText(long ticks) {
        return (ticks + 19) / 20 + "s";
    }
}
