package org.tp.tcdex.client.hud;

import com.mojang.blaze3d.vertex.VertexConsumer;
import net.minecraft.client.Minecraft;
import net.minecraft.client.gui.Font;
import net.minecraft.client.gui.GuiGraphics;
import net.minecraft.client.renderer.RenderType;
import net.minecraft.locale.Language;
import net.minecraft.network.chat.Component;
import net.minecraft.world.entity.Entity;
import net.minecraft.world.entity.LivingEntity;
import net.minecraft.world.entity.player.Player;
import net.minecraft.world.entity.projectile.ProjectileUtil;
import net.minecraft.world.level.ClipContext;
import net.minecraft.world.phys.AABB;
import net.minecraft.world.phys.BlockHitResult;
import net.minecraft.world.phys.EntityHitResult;
import net.minecraft.world.phys.HitResult;
import net.minecraft.world.phys.Vec3;
import org.joml.Matrix4f;
import org.tp.tcdex.api.element.Element;
import org.tp.tcdex.core.config.ConfigSnapshot;

import javax.annotation.Nullable;
import java.util.Locale;

/**
 * 命运2《终焉之形》(Destiny 2: The Final Shape) 几何视觉原语与布局基准库。
 * <p>
 * 基于 {@link RenderType#gui()} 直接提交浮点顶点四边形，零外部贴图依赖即可绘制：
 * 45° 旋转菱形徽章、空心终结技菱形准星、斜切超能分段条以及平滑水平渐变底板。
 */
public final class DestinyHudStyle {

    // ===== 命运2 标志性色板 =====
    public static final int SLATE_DEEP = 0xDC080B12;
    public static final int SLATE_BG = 0xB80B1019;
    public static final int SLATE_SOFT = 0x7A0B1019;
    public static final int BORDER_STEEL = 0x88687B92;
    public static final int BORDER_BRIGHT = 0xCCD6E4F0;

    public static final int SUPER_GOLD = 0xFFF5C842;
    public static final int SUPER_GOLD_BRIGHT = 0xFFFFEA8A;
    public static final int SUPER_CHARGE_CYAN = 0xFF6CE5FF;

    public static final int PRISM_LIGHT = 0xFF8BE8FF;
    public static final int PRISM_DARK = 0xFFEB984E;
    public static final int PRISM_TRANSCENDENT = 0xFFFF59A6;
    public static final int PRISM_TRANSCENDENT_GLOW = 0xFFFFA8D4;

    public static final int VITALITY_WHITE = 0xFFF2F7FC;
    public static final int SHIELD_BODY = 0xFFD9F3FF;
    public static final int SHIELD_EDGE = 0xFF5CD8FF;
    public static final int HEALTH_CRITICAL = 0xFFFF3B30;
    public static final int HEALTH_CRITICAL_DARK = 0xAA6E0E0A;
    public static final int OVERSHIELD_CYAN = 0xFF5CE1E6;
    public static final int POWER_GOLD = 0xFFFFDC5E;
    public static final int BUFF_TEAL = 0xFF4ADBC8;
    public static final int DEBUFF_CRIMSON = 0xFFFF4D4D;
    public static final int COMBATANT_RED = 0xFFE64833;
    public static final int BOSS_GOLD = 0xFFE8B931;

    // ===== 左下角技能簇统一几何尺寸 =====
    public static final int CLUSTER_MARGIN_X = 8;
    public static final int EMBLEM_CENTER_OFFSET_X = 9;
    public static final int BARS_OFFSET_X = 21;
    public static final int BARS_WIDTH = 75;

    private DestinyHudStyle() {
    }

    /**
     * 计算左下角技能簇基准 X。
     */
    public static int clusterX() {
        return CLUSTER_MARGIN_X;
    }

    /**
     * 计算左下角技能簇顶部基准 Y（当窗口极窄导致与原版快捷栏冲突时自动上移避让）。
     */
    public static int clusterY(int guiWidth, int guiHeight) {
        int hotbarLeft = guiWidth / 2 - 91;
        int clusterRight = CLUSTER_MARGIN_X + BARS_OFFSET_X + BARS_WIDTH + 14;
        int baseBottom = clusterRight < hotbarLeft ? guiHeight - 6 : guiHeight - 42;
        return baseBottom - 36 + ConfigSnapshot.get().hud().chainHudYOffset();
    }

    public static int withAlpha(int rgbOrArgb, float alphaMultiplier) {
        int baseA = (rgbOrArgb >>> 24) & 0xFF;
        if (baseA == 0) {
            baseA = 255;
        }
        int a = Math.max(0, Math.min(255, Math.round(baseA * alphaMultiplier)));
        return (a << 24) | (rgbOrArgb & 0x00FFFFFF);
    }

    public static int setAlpha(int rgb, int alpha255) {
        int a = Math.max(0, Math.min(255, alpha255));
        return (a << 24) | (rgb & 0x00FFFFFF);
    }

    /**
     * 命运2 标志性 M:SS 计时文本（如 0:05、0:12、1:04）。
     */
    public static String formatTimer(long ticks) {
        long totalSec = Math.max(0L, (ticks + 19L) / 20L);
        long min = totalSec / 60L;
        long sec = totalSec % 60L;
        return String.format(Locale.ROOT, "%d:%02d", min, sec);
    }

    /**
     * 获取元素本地化单字/双字母徽记（保证在微缩槽位内以 1.0x 原生像素清晰渲染）。
     */
    public static String elementSigil(Element element) {
        String key = "hud.tcdex.chain.sigil." + element.id();
        Language lang = Language.getInstance();
        if (lang.has(key)) {
            return lang.getOrDefault(key);
        }
        String full = Component.translatable("modifier.tcdex.elemental.element." + element.id()).getString().trim();
        if (full.isEmpty()) {
            return "?";
        }
        int end = full.offsetByCodePoints(0, 1);
        return full.substring(0, end);
    }

    /**
     * 绘制实心加描边的 45° 命运2 菱形。
     */
    public static void drawDiamond(GuiGraphics g, float cx, float cy, float radius, int fillArgb, int borderArgb) {
        if ((borderArgb >>> 24) != 0) {
            fillDiamondRaw(g, cx, cy, radius, borderArgb);
            fillDiamondRaw(g, cx, cy, Math.max(0.5f, radius - 1.0f), fillArgb);
        } else {
            fillDiamondRaw(g, cx, cy, radius, fillArgb);
        }
    }

    public static void fillDiamondRaw(GuiGraphics g, float cx, float cy, float r, int argb) {
        if (r <= 0.0f || (argb >>> 24) == 0) {
            return;
        }
        VertexConsumer vc = g.bufferSource().getBuffer(RenderType.gui());
        Matrix4f m = g.pose().last().pose();
        putVertex(vc, m, cx, cy - r, argb);
        putVertex(vc, m, cx - r, cy, argb);
        putVertex(vc, m, cx, cy + r, argb);
        putVertex(vc, m, cx + r, cy, argb);
    }

    /**
     * 绘制空心 45° 命运2 菱形线框（如破绽终结技准星标记）。
     */
    public static void drawHollowDiamond(GuiGraphics g, float cx, float cy, float outerR, float thickness, int argb) {
        if (outerR <= 0.0f || thickness <= 0.0f || (argb >>> 24) == 0) {
            return;
        }
        float innerR = Math.max(0.2f, outerR - thickness);
        VertexConsumer vc = g.bufferSource().getBuffer(RenderType.gui());
        Matrix4f m = g.pose().last().pose();
        // Top-Left edge
        putQuad(vc, m, cx, cy - outerR, cx - outerR, cy, cx - innerR, cy, cx, cy - innerR, argb);
        // Bottom-Left edge
        putQuad(vc, m, cx - outerR, cy, cx, cy + outerR, cx, cy + innerR, cx - innerR, cy, argb);
        // Bottom-Right edge
        putQuad(vc, m, cx, cy + outerR, cx + outerR, cy, cx + innerR, cy, cx, cy + innerR, argb);
        // Top-Right edge
        putQuad(vc, m, cx + outerR, cy, cx, cy - outerR, cx, cy - innerR, cx + innerR, cy, argb);
    }

    /**
     * 绘制斜切平行四边形进度块（命运2 超能条/超越条标志性斜切段）。
     */
    public static void fillSkewed(GuiGraphics g, float x1, float y1, float x2, float y2, float skew, int argb) {
        if (x2 <= x1 || y2 <= y1 || (argb >>> 24) == 0) {
            return;
        }
        VertexConsumer vc = g.bufferSource().getBuffer(RenderType.gui());
        Matrix4f m = g.pose().last().pose();
        putVertex(vc, m, x1 + skew, y1, argb);
        putVertex(vc, m, x1, y2, argb);
        putVertex(vc, m, x2, y2, argb);
        putVertex(vc, m, x2 + skew, y1, argb);
    }

    /**
     * 绘制水平线性渐变矩形（如左侧 Buff 行背板、中央横幅两侧渐隐底带）。
     */
    public static void fillHorizontalGradient(GuiGraphics g, float x1, float y1, float x2, float y2, int leftArgb, int rightArgb) {
        if (x2 <= x1 || y2 <= y1 || ((leftArgb >>> 24) == 0 && (rightArgb >>> 24) == 0)) {
            return;
        }
        VertexConsumer vc = g.bufferSource().getBuffer(RenderType.gui());
        Matrix4f m = g.pose().last().pose();
        putVertex(vc, m, x1, y1, leftArgb);
        putVertex(vc, m, x1, y2, leftArgb);
        putVertex(vc, m, x2, y2, rightArgb);
        putVertex(vc, m, x2, y1, rightArgb);
    }

    /**
     * 绘制中央高、两侧渐隐至全透明的命运2 横幅底带。
     */
    public static void drawCenterFadeRibbon(GuiGraphics g, float centerX, float y1, float y2, float halfWidth, int centerArgb) {
        int zeroArgb = centerArgb & 0x00FFFFFF;
        float plateau = halfWidth * 0.45f;
        fillHorizontalGradient(g, centerX - halfWidth, y1, centerX - plateau, y2, zeroArgb, centerArgb);
        fillHorizontalGradient(g, centerX - plateau, y1, centerX + plateau, y2, centerArgb, centerArgb);
        fillHorizontalGradient(g, centerX + plateau, y1, centerX + halfWidth, y2, centerArgb, zeroArgb);
    }

    /**
     * 绘制 1px 矩形描边。
     */
    public static void drawBorder(GuiGraphics g, int x, int y, int w, int h, int argb) {
        g.fill(x, y, x + w, y + 1, argb);
        g.fill(x, y + h - 1, x + w, y + h, argb);
        g.fill(x, y + 1, x + 1, y + h - 1, argb);
        g.fill(x + w - 1, y + 1, x + w, y + h - 1, argb);
    }

    /**
     * 绘制命运2 战术按键小方标（如 [X] / [V] / [C]），保证四周留白不贴边。
     */
    public static int drawKeycap(GuiGraphics g, Font font, String keyLabel, int x, int y, int borderArgb, int textArgb) {
        int textW = font.width(keyLabel);
        int boxW = Math.max(11, textW + 5);
        int boxH = 11;
        g.fill(x, y, x + boxW, y + boxH, SLATE_DEEP);
        drawBorder(g, x, y, boxW, boxH, borderArgb);
        g.drawString(font, keyLabel, x + (boxW - textW + 1) / 2, y + 2, textArgb, false);
        return boxW;
    }

    /**
     * 命运2 远距准星生物射线检测（默认最大 24 格，受实心方块遮挡裁剪），
     * 解决原版 {@code mc.hitResult} 在生存模式下仅 3 格近战距离内才能显示目标血盾条与触发远程连携的问题。
     */
    @Nullable
    public static LivingEntity pickCrosshairLiving(Minecraft mc, double maxDistance) {
        Entity cam = mc.getCameraEntity();
        if (cam == null || mc.level == null) {
            return null;
        }
        if (mc.hitResult instanceof EntityHitResult directHit
                && directHit.getEntity() instanceof LivingEntity directLiving
                && !(directLiving instanceof Player)
                && directLiving.isAlive()) {
            return directLiving;
        }
        Vec3 eye = cam.getEyePosition(1.0f);
        Vec3 look = cam.getViewVector(1.0f);
        Vec3 end = eye.add(look.scale(maxDistance));
        BlockHitResult blockHit = mc.level.clip(new ClipContext(
                eye, end, ClipContext.Block.COLLIDER, ClipContext.Fluid.NONE, cam));
        double effectiveDistSq = blockHit.getType() != HitResult.Type.MISS
                ? blockHit.getLocation().distanceToSqr(eye)
                : maxDistance * maxDistance;
        Vec3 effectiveEnd = blockHit.getType() != HitResult.Type.MISS ? blockHit.getLocation() : end;

        AABB searchBox = cam.getBoundingBox().expandTowards(look.scale(maxDistance)).inflate(1.0);
        EntityHitResult entityHit = ProjectileUtil.getEntityHitResult(
                cam, eye, effectiveEnd, searchBox,
                e -> e instanceof LivingEntity living && !(living instanceof Player) && !e.isSpectator() && e.isPickable() && living.isAlive(),
                effectiveDistSq
        );
        return entityHit != null && entityHit.getEntity() instanceof LivingEntity found ? found : null;
    }

    private static void putQuad(
            VertexConsumer vc, Matrix4f m,
            float x0, float y0, float x1, float y1, float x2, float y2, float x3, float y3,
            int argb
    ) {
        putVertex(vc, m, x0, y0, argb);
        putVertex(vc, m, x1, y1, argb);
        putVertex(vc, m, x2, y2, argb);
        putVertex(vc, m, x3, y3, argb);
    }

    private static void putVertex(VertexConsumer vc, Matrix4f m, float x, float y, int argb) {
        int a = (argb >>> 24) & 0xFF;
        int r = (argb >>> 16) & 0xFF;
        int g = (argb >>> 8) & 0xFF;
        int b = argb & 0xFF;
        vc.vertex(m, x, y, 0.0f).color(r, g, b, a).endVertex();
    }
}
