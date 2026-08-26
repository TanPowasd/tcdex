package org.tp.tcdex.hud;

import net.minecraft.client.Minecraft;
import net.minecraft.client.gui.Font;
import net.minecraft.client.gui.GuiGraphics;
import net.minecraft.client.resources.sounds.SimpleSoundInstance;
import net.minecraft.network.chat.Component;
import net.minecraft.sounds.SoundEvents;
import net.minecraftforge.api.distmarker.Dist;
import net.minecraftforge.client.event.RenderGuiEvent;
import net.minecraftforge.eventbus.api.SubscribeEvent;
import net.minecraftforge.fml.common.Mod;
import org.tp.tcdex.Config;
import org.tp.tcdex.Tcdex;
import org.tp.tcdex.chain.ChainEntry;
import org.tp.tcdex.chain.MomentumPhase;
import org.tp.tcdex.element.Element;

import java.util.List;
import java.util.Locale;
import java.util.Map;
import java.util.HashMap;

/**
 * 连携时间轴 HUD（v2.2）。
 *
 * <p>渲染在热键栏上方，自上而下四层（连携信息的单一来源）：
 * <ol>
 *   <li>档位格（3 小格，命运2 超能表语言）+ 档位徽标 ←→ 时机倍率
 *       （成熟期金色脉冲 + 入窗提示音）；</li>
 *   <li>主链时间轴——色块宽度 ∝ 贡献占比，透明度 ∝ 剩余寿命，
 *       块内元素符号（色盲可读），新入链白→本色闪帧；行尾 [R] 键位提示；</li>
 *   <li>焦点链条（半高细条），行尾 [F] 键位提示；</li>
 *   <li>群体溢出条——10 格，满槽金色脉冲「◆升格就绪◆」（伴随提示音）；
 *       其下小字显示连携增益 / 引爆冷却剩余。</li>
 * </ol>
 *
 * <p><b>极简模式</b>（{@code chainHudMinimal}）：平时整块淡出，
 * 仅在成熟窗口 / 衰退期 / 升格就绪时淡入——注意力触发的可见性
 * （借鉴命运2 Immersive HUD 思路）。</p>
 */
@Mod.EventBusSubscriber(modid = Tcdex.MODID, bus = Mod.EventBusSubscriber.Bus.FORGE, value = Dist.CLIENT)
public final class ChainTimelineHud {

    /** 时间轴总宽（对齐原版热键栏 182px 中的 162px 槽位区） */
    private static final int TIMELINE_WIDTH = 162;
    private static final int TIMELINE_HEIGHT = 6;
    /** 焦点链条高度（主链的一半） */
    private static final int FOCUS_HEIGHT = 3;
    /** 溢出条格数 */
    private static final int OVERFLOW_CELLS = 10;
    /** 新元素入链闪帧时长（ms） */
    private static final long FLASH_MS = 220;
    /** 提示音后的徽标强脉冲时长（ms） */
    private static final long CUE_PULSE_MS = 1500;
    /** 极简模式淡入/淡出时长（ms） */
    private static final long FADE_MS = 300;

    /** 上一次同步到的时机阶段（沿检测：进入成熟窗口） */
    private static int lastPhaseOrdinal = -1;
    /** 上一次的升格就绪状态（沿检测：满槽瞬间） */
    private static boolean lastCharged = false;
    /** 提示音后徽标保持强脉冲的截止时间 */
    private static long cuePulseUntilMs = 0L;
    /** 极简模式可见性状态机 */
    private static boolean minimalVisible = true;
    private static long visibilityChangedMs = 0L;
    /** ×倍率文本缓存 */
    private static int cachedMultKey = -1;
    private static String cachedMultText = "×1.00";
    /** 元素符号缓存（本地化名首字；翻译缺失时回退英文 id 首字母） */
    private static final Map<Element, String> GLYPHS = new HashMap<>();

    private ChainTimelineHud() {
    }

    @SubscribeEvent
    public static void onRender(RenderGuiEvent.Post event) {
        if (!Config.chainTimelineHud) {
            return;
        }
        Minecraft mc = Minecraft.getInstance();
        if (mc.player == null || mc.options.hideGui) {
            return;
        }
        List<ChainEntry> chain = ChainHud.getMainChain();
        List<ChainEntry> focus = ChainHud.getFocusChain();
        boolean hasOverflow = ChainHud.getGroupOverflow() > 0.01f || ChainHud.isOverflowCharged();
        if (chain.isEmpty() && focus.isEmpty() && !hasOverflow) {
            lastPhaseOrdinal = -1; // HUD 完全隐藏后重置沿检测
            lastCharged = false;
            minimalVisible = true;
            return;
        }

        GuiGraphics g = event.getGuiGraphics();
        Font font = mc.font;
        long nowGameTime = mc.level != null ? mc.level.getGameTime() : 0L;
        long nowMs = System.currentTimeMillis();

        // ===== 沿检测（无论极简模式是否隐藏都要执行） =====
        int phaseOrdinal = ChainHud.getMomentumPhase();
        if (phaseOrdinal == MomentumPhase.MATURITY.ordinal() && lastPhaseOrdinal != phaseOrdinal) {
            mc.getSoundManager().play(SimpleSoundInstance.forUI(
                    SoundEvents.EXPERIENCE_ORB_PICKUP, 0.62f, 0.55f));
            cuePulseUntilMs = nowMs + CUE_PULSE_MS;
        }
        lastPhaseOrdinal = phaseOrdinal;

        boolean charged = ChainHud.isOverflowCharged();
        if (charged && !lastCharged) {
            // 升格就绪：与成熟窗口用不同音色（钟声）
            mc.getSoundManager().play(SimpleSoundInstance.forUI(
                    SoundEvents.NOTE_BLOCK_BELL.value(), 1.05f, 0.45f));
        }
        lastCharged = charged;

        MomentumPhase phase = momentumPhase(phaseOrdinal);
        boolean cueActive = nowMs < cuePulseUntilMs;

        // ===== 极简模式：注意力触发的可见性 + 平滑淡入淡出 =====
        boolean attention = phase != MomentumPhase.GROWTH || charged;
        boolean targetVisible = !Config.chainHudMinimal || attention;
        if (targetVisible != minimalVisible) {
            minimalVisible = targetVisible;
            visibilityChangedMs = nowMs;
        }
        float alphaScale = Config.chainHudMinimal
                ? Math.min(1.0f, (nowMs - visibilityChangedMs) / (float) FADE_MS)
                : 1.0f;
        if (alphaScale <= 0.0f) {
            return; // 极简模式下完全隐藏
        }

        int centerX = g.guiWidth() / 2;
        int baseY = g.guiHeight() - 83 - Config.chainHudYOffset;
        int barLeft = centerX - TIMELINE_WIDTH / 2;
        int barRight = centerX + TIMELINE_WIDTH / 2;

        // ===== 第 1 层：档位格 + 档位徽标 + 时机倍率 =====
        int tier = ChainHud.getTier();
        if (tier > 0) {
            // 档位小格（命运2 超能分段语言）：点亮几格就是几档
            int tierColor = switch (tier) {
                case 3 -> 0xFFB455FF;
                case 2 -> 0xFFFFC94D;
                default -> 0xFFF2F2F2;
            };
            for (int i = 0; i < 3; i++) {
                int px = barLeft + i * 6;
                g.fill(px, baseY - 9, px + 4, baseY - 6,
                        scaleArgb(i < tier ? tierColor : 0x50FFFFFF, alphaScale));
            }

            String badge = switch (tier) {
                case 3 -> "III 原命崩解";
                case 2 -> "II 元素风暴";
                default -> "I 连携引爆";
            };
            int badgeColor = cueActive ? pulseGold() : tierColor;
            g.drawString(font, badge, barLeft + 20, baseY - 11,
                    scaleArgb(badgeColor, alphaScale), true);

            // 成熟窗口金色脉冲；衰退红色警示；其余灰色
            int phaseColor = phase == MomentumPhase.MATURITY ? 0xFFFFD700
                    : phase == MomentumPhase.DECLINE ? 0xFFFF5555 : 0xFFAAAAAA;
            int multAlpha = phase == MomentumPhase.MATURITY || cueActive ? pulse() : 0xFF;
            String mult = multiplierText(ChainHud.getMomentumMultiplier());
            int multWidth = font.width(mult);
            g.drawString(font, mult, barRight - multWidth, baseY - 11,
                    scaleArgb((multAlpha << 24) | (phaseColor & 0xFFFFFF), alphaScale), true);
        }

        // ===== 第 2 层：主链时间轴 =====
        float totalContribution = 0.0f;
        for (ChainEntry entry : chain) {
            totalContribution += entry.contribution();
        }
        int x = barLeft;
        if (!chain.isEmpty() && totalContribution > 0.0f) {
            boolean blink = phase == MomentumPhase.DECLINE && (nowGameTime / 10L) % 2L == 0L;
            for (ChainEntry entry : chain) {
                float share = entry.contribution() / totalContribution;
                int width = Math.max(4, Math.round(TIMELINE_WIDTH * share));
                int rgb = flashBlend(entry.element(), nowMs);
                long age = Math.max(0L, nowGameTime - entry.lastUsedTime());
                // 时间轴寿命用「实际清空时机」：整链会在脱战 OUT_OF_COMBAT_CLEAR_TICKS
                // 时被清空，比单条目 300 tick 更短时 HUD 应反映真实剩余（审计 #29）。
                float lifeFrac = Math.max(0.0f, 1.0f - age / (float) effectiveLifetime());
                int alpha = (int) ((70 + 160 * lifeFrac) * alphaScale);
                g.fill(x, baseY, x + width - 1, baseY + TIMELINE_HEIGHT, (alpha << 24) | rgb);
                // 块内元素符号（宽度足够才画，色盲/弱光环境可读）
                String glyph = glyphOf(entry.element());
                int glyphWidth = font.width(glyph);
                if (width >= glyphWidth + 3) {
                    g.drawString(font, glyph, x + (width - glyphWidth) / 2, baseY - 2,
                            scaleArgb(0xFFFFFFFF, alphaScale), true);
                }
                if (blink) {
                    g.fill(x, baseY, x + width - 1, baseY + 1, scaleArgb(0xFFFF5555, alphaScale));
                    g.fill(x, baseY + TIMELINE_HEIGHT - 1, x + width - 1, baseY + TIMELINE_HEIGHT,
                            scaleArgb(0xFFFF5555, alphaScale));
                }
                x += width;
            }
            // 行尾键位提示：引爆键 R
            g.drawString(font, "[R]", barRight + 4, baseY - 2, scaleArgb(0xFF888888, alphaScale), true);
        } else {
            g.fill(barLeft, baseY, barRight, baseY + TIMELINE_HEIGHT, scaleArgb(0x28FFFFFF, alphaScale));
        }

        // ===== 第 3 层：焦点链条（半高细条）+ 终结键提示 =====
        float focusTotal = 0.0f;
        for (ChainEntry entry : focus) {
            focusTotal += entry.contribution();
        }
        if (!focus.isEmpty() && focusTotal > 0.0f) {
            int fx = barLeft;
            for (ChainEntry entry : focus) {
                float share = entry.contribution() / focusTotal;
                int width = Math.max(4, Math.round(TIMELINE_WIDTH * share));
                long age = Math.max(0L, nowGameTime - entry.lastUsedTime());
                float lifeFrac = Math.max(0.0f, 1.0f - age / (float) effectiveLifetime());
                int alpha = (int) ((45 + 110 * lifeFrac) * alphaScale);
                g.fill(fx, baseY + 9, fx + width - 1, baseY + 9 + FOCUS_HEIGHT,
                        (alpha << 24) | flashBlend(entry.element(), nowMs));
                fx += width;
            }
            g.drawString(font, "[F]", barRight + 4, baseY + 6, scaleArgb(0xFF888888, alphaScale), true);
        }

        // ===== 第 4 层：群体溢出条 + 增益/冷却状态字 =====
        int barY = baseY + 15;
        if (hasOverflow) {
            float overflow = ChainHud.getGroupOverflow();
            int cellW = TIMELINE_WIDTH / OVERFLOW_CELLS - 1;
            for (int i = 0; i < OVERFLOW_CELLS; i++) {
                float threshold = (i + 1) * (org.tp.tcdex.chain.ChainManager.OVERFLOW_FULL_THRESHOLD / OVERFLOW_CELLS);
                boolean filled = overflow >= threshold - 0.01f;
                int cx = barLeft + i * (TIMELINE_WIDTH / OVERFLOW_CELLS);
                int color = filled ? (charged ? pulseGold() : 0xFF7FDFFF) : 0x30FFFFFF;
                g.fill(cx, barY, cx + cellW, barY + FOCUS_HEIGHT, scaleArgb(color, alphaScale));
            }
            if (charged && !cueActive) {
                g.drawString(font, "◆升格就绪◆", barRight + 4, barY - 3,
                        scaleArgb(0xFFFFD700, alphaScale), true);
            }
        }

        String status = statusText(ChainHud.getChainBuffTicks(), ChainHud.getDetonateCooldown());
        if (!status.isEmpty()) {
            int statusWidth = font.width(status);
            g.drawString(font, status, centerX - statusWidth / 2, barY + FOCUS_HEIGHT + 3,
                    scaleArgb(0xFF9A9A9A, alphaScale), true);
        }
    }

    /**
     * 元素符号：本地化名首字（烈/电/虚/冰/缚/月/棱/落/罡/水），
     * 翻译缺失时回退英文 id 首字母大写。结果缓存。
     */
    private static String glyphOf(Element element) {
        return GLYPHS.computeIfAbsent(element, e -> {
            String localized = Component.translatable("modifier.tcdex.elemental.element." + e.getId()).getString();
            if (!localized.isEmpty() && !localized.contains(".")) { // 含"."说明翻译缺失回退成了 key 本身
                return localized.substring(0, 1);
            }
            return e.getId().substring(0, 1).toUpperCase(Locale.ROOT);
        });
    }

    /**
     * 元素色 → 白色的入链闪帧混合。
     *
     * @return 混合后的 RGB（不含 alpha）
     */
    private static int flashBlend(Element element, long nowMs) {
        int rgb = element.getColor() & 0x00FFFFFF;
        long start = ChainHud.getFlashStartMs(element);
        if (start <= 0L) {
            return rgb;
        }
        float f = 1.0f - (nowMs - start) / (float) FLASH_MS;
        if (f <= 0.0f) {
            return rgb;
        }
        f = Math.min(1.0f, f) * 0.85f;
        int r = (rgb >> 16) & 0xFF, gr = (rgb >> 8) & 0xFF, b = rgb & 0xFF;
        r += (int) ((255 - r) * f);
        gr += (int) ((255 - gr) * f);
        b += (int) ((255 - b) * f);
        return (r << 16) | (gr << 8) | b;
    }

    /** 按 ARGB 缩放整体不透明度（极简模式淡入淡出用） */
    private static int scaleArgb(int argb, float scale) {
        int a = (argb >>> 24) & 0xFF;
        int scaled = (int) (a * scale);
        return (scaled << 24) | (argb & 0x00FFFFFF);
    }

    /** ×倍率文本（按 0.01 粒度缓存，避免每帧 String.format 分配） */
    private static String multiplierText(float mult) {
        int key = Math.round(mult * 100.0f);
        if (key != cachedMultKey) {
            cachedMultKey = key;
            cachedMultText = String.format(Locale.ROOT, "×%.2f", key / 100.0f);
        }
        return cachedMultText;
    }

    /** 增益/冷却状态字（两者都无则返回空串不占位） */
    private static String statusText(int buffTicks, int cooldownTicks) {
        StringBuilder sb = new StringBuilder();
        if (buffTicks > 0) {
            sb.append("增益 ").append((buffTicks + 19) / 20).append("s");
        }
        if (cooldownTicks > 0) {
            if (sb.length() > 0) {
                sb.append(" · ");
            }
            sb.append("引爆 ").append((cooldownTicks + 19) / 20).append("s");
        }
        return sb.toString();
    }

    private static MomentumPhase momentumPhase(int ordinal) {
        MomentumPhase[] values = MomentumPhase.values();
        return ordinal >= 0 && ordinal < values.length ? values[ordinal] : MomentumPhase.GROWTH;
    }

    /**
     * 时间轴有效寿命：整链会在脱战 {@code OUT_OF_COMBAT_CLEAR_TICKS} 时被清空，
     * 若该值小于单条目寿命 {@code CHAIN_LIFETIME_TICKS}，HUD 按实际清空时机显示
     * （审计 #29：旧实现恒按 300 tick 画剩余，玩家以为还有 5 秒链却提前消失）。
     * 脱战清空被配置为 0（关闭）时回退到单条目寿命。
     */
    private static float effectiveLifetime() {
        int outOfCombat = org.tp.tcdex.chain.ChainManager.OUT_OF_COMBAT_CLEAR_TICKS;
        if (outOfCombat <= 0) {
            return org.tp.tcdex.chain.ChainManager.CHAIN_LIFETIME_TICKS;
        }
        return Math.min(org.tp.tcdex.chain.ChainManager.CHAIN_LIFETIME_TICKS, outOfCombat);
    }

    /** 脉冲透明度（0–255） */
    private static int pulse() {
        return (int) (155 + 100 * Math.abs(Math.sin(System.currentTimeMillis() / 200.0)));
    }

    private static int pulseGold() {
        int p = pulse();
        return (p << 16) | ((int) (p * 0.84f) << 8) | 0xFF000000;
    }
}
