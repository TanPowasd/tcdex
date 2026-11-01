package org.tp.tcdex.client.hud;

import net.minecraft.client.Minecraft;
import net.minecraft.client.gui.Font;
import net.minecraft.client.gui.GuiGraphics;
import net.minecraft.network.chat.Component;
import net.minecraft.world.effect.MobEffects;
import net.minecraft.world.entity.player.Player;
import net.minecraftforge.client.event.CustomizeGuiOverlayEvent;
import net.minecraftforge.client.event.RenderGuiEvent;
import net.minecraftforge.client.event.RenderGuiOverlayEvent;
import net.minecraftforge.client.gui.overlay.ForgeGui;
import net.minecraftforge.client.gui.overlay.VanillaGuiOverlay;
import org.tp.tcdex.core.config.ConfigSnapshot;
import org.tp.tcdex.state.client.ClientCombatStateCache;

/**
 * 命运2 风格顶部居中二段式生命 + 光能护盾长条 HUD（{@code PlayerShieldOverlay}）。
 * <p>
 * 默认接管并隐藏原版爱心血条与护甲图标（可通过 {@code destinyTakeoverVanillaHealth} 切回原版）：
 * 左段为底血段（护盾存在时呈纯白一体色，破盾瞬间切换命运2 标志性危急猩红脉冲），
 * 右段为光能护盾段（受击消耗、脱战回充白青流光），上方叠加金/青过载吸收盾细条，并自动避让原版 Boss 血条。
 */
public final class PlayerShieldOverlay {

    private static final int TOTAL_WIDTH = 148;
    private static final int HEALTH_SEG_WIDTH = 54;
    private static final int SEG_GAP = 2;
    private static final int SHIELD_SEG_WIDTH = TOTAL_WIDTH - HEALTH_SEG_WIDTH - SEG_GAP;
    private static final int BAR_HEIGHT = 5;
    private static final long IDLE_DIM_DELAY_MS = 4500L;

    private static int bossBarBottomY;
    private static long lastActiveMs;

    private PlayerShieldOverlay() {
    }

    public static void onRenderGuiPre(RenderGuiEvent.Pre event) {
        bossBarBottomY = 0;
    }

    public static void onBossBarProgress(CustomizeGuiOverlayEvent.BossEventProgress event) {
        bossBarBottomY = Math.max(bossBarBottomY, event.getY() + event.getIncrement());
    }

    public static void onRenderGuiOverlayPre(RenderGuiOverlayEvent.Pre event) {
        ConfigSnapshot.HudSettings hud = ConfigSnapshot.get().hud();
        if (!hud.playerShieldHud() || !hud.destinyTakeoverVanillaHealth()) {
            return;
        }
        Minecraft mc = Minecraft.getInstance();
        if (mc.player == null || mc.options.hideGui) {
            return;
        }
        if (mc.gui instanceof ForgeGui forgeGui && forgeGui.shouldDrawSurvivalElements()) {
            if (event.getOverlay() == VanillaGuiOverlay.PLAYER_HEALTH.type()
                    || event.getOverlay() == VanillaGuiOverlay.ARMOR_LEVEL.type()) {
                event.setCanceled(true);
            }
        }
    }

    public static void render(RenderGuiEvent.Post event) {
        ConfigSnapshot.HudSettings hud = ConfigSnapshot.get().hud();
        if (!hud.playerShieldHud()) {
            return;
        }
        Minecraft mc = Minecraft.getInstance();
        Player player = mc.player;
        if (player == null || mc.options.hideGui || player.getHealth() <= 0.0f) {
            return;
        }

        boolean takeover = hud.destinyTakeoverVanillaHealth();
        boolean survival = mc.gui instanceof ForgeGui forgeGui && forgeGui.shouldDrawSurvivalElements();
        float maxShield = ClientCombatStateCache.playerMaxShield();
        float shield = ClientCombatStateCache.playerShield();

        if (!takeover) {
            // 保留原版爱心血条时，仅在护盾受损且未归零时绘制经典护盾条
            if (maxShield <= 0.0f) {
                return;
            }
            float ratio = Math.max(0.0f, Math.min(1.0f, shield / maxShield));
            if (ratio <= 0.0f || ratio >= 1.0f) {
                return;
            }
            renderClassicShieldOnly(event.getGuiGraphics(), mc, hud, ratio);
            return;
        }

        boolean shieldDamaged = maxShield > 0.0f && shield < maxShield - 0.05f;
        if (!survival && !shieldDamaged && ClientCombatStateCache.chainNotes().isEmpty()) {
            return;
        }

        float maxHealth = Math.max(1.0f, player.getMaxHealth());
        float health = Math.max(0.0f, Math.min(maxHealth, player.getHealth()));
        float healthRatio = health / maxHealth;
        float shieldRatio = maxShield > 0.0f ? Math.max(0.0f, Math.min(1.0f, shield / maxShield)) : 0.0f;
        float absorption = Math.max(0.0f, player.getAbsorptionAmount());

        long nowMs = System.currentTimeMillis();
        boolean activeCombat = healthRatio < 0.995f
                || (maxShield > 0.0f && shieldRatio < 0.995f)
                || absorption > 0.01f
                || player.hurtTime > 0
                || !ClientCombatStateCache.chainNotes().isEmpty()
                || ClientCombatStateCache.finaleTicks() > 0;
        if (activeCombat) {
            lastActiveMs = nowMs;
        }

        long idleMs = nowMs - lastActiveMs;
        float alpha = idleMs <= IDLE_DIM_DELAY_MS
                ? 1.0f
                : Math.max(0.45f, 1.0f - (idleMs - IDLE_DIM_DELAY_MS) / 1200.0f * 0.55f);

        GuiGraphics g = event.getGuiGraphics();
        Font font = mc.font;
        int centerX = g.guiWidth() / 2 + hud.playerShieldHudXOffset();
        int baseX = centerX - TOTAL_WIDTH / 2;
        int baseY = Math.max(12, bossBarBottomY + 4) + hud.playerShieldHudYOffset();

        boolean hasShieldSegment = maxShield > 0.0f;
        boolean criticalState = hasShieldSegment ? shield <= 0.05f : healthRatio <= 0.45f;
        float pulse = 0.5f + 0.5f * (float) Math.sin(nowMs * 0.016);

        g.pose().pushPose();
        g.pose().translate(0.0f, 0.0f, 250.0f);
        try {
            // 1. 破盾危急外发光与命运2 1.0x 锐利警告标
            if (criticalState) {
                int dangerGlow = DestinyHudStyle.setAlpha(DestinyHudStyle.HEALTH_CRITICAL, 45 + Math.round(65 * pulse));
                g.fill(baseX - 2, baseY - 2, baseX + TOTAL_WIDTH + 2, baseY + BAR_HEIGHT + 2, dangerGlow);
                Component warn = Component.translatable("hud.tcdex.d2.shield_break");
                int warnColor = DestinyHudStyle.setAlpha(0xFFFF6B63, 195 + Math.round(60 * pulse));
                g.drawCenteredString(font, warn, centerX, baseY + BAR_HEIGHT + 3, warnColor);
            }

            // 2. 底框与精密分段槽
            int frameBg = DestinyHudStyle.withAlpha(DestinyHudStyle.SLATE_DEEP, alpha);
            int borderCol = criticalState
                    ? DestinyHudStyle.withAlpha(DestinyHudStyle.HEALTH_CRITICAL, alpha)
                    : DestinyHudStyle.withAlpha(DestinyHudStyle.BORDER_STEEL, alpha);
            g.fill(baseX - 1, baseY - 1, baseX + TOTAL_WIDTH + 1, baseY + BAR_HEIGHT + 1, frameBg);
            DestinyHudStyle.drawBorder(g, baseX - 1, baseY - 1, TOTAL_WIDTH + 2, BAR_HEIGHT + 2, borderCol);

            int healthBarW = hasShieldSegment ? HEALTH_SEG_WIDTH : TOTAL_WIDTH;
            int healthFill = Math.round(healthBarW * healthRatio);
            int healthColor = resolveHealthColor(player, criticalState, alpha);
            if (criticalState) {
                g.fill(baseX, baseY, baseX + healthBarW, baseY + BAR_HEIGHT,
                        DestinyHudStyle.withAlpha(DestinyHudStyle.HEALTH_CRITICAL_DARK, alpha));
            }
            if (healthFill > 0) {
                g.fill(baseX, baseY, baseX + healthFill, baseY + BAR_HEIGHT, healthColor);
                g.fill(baseX, baseY, baseX + healthFill, baseY + 1, DestinyHudStyle.withAlpha(0xAAFFFFFF, alpha));
            }

            // 3. 右段：命运2 光能护盾段
            if (hasShieldSegment) {
                int dividerX = baseX + HEALTH_SEG_WIDTH;
                g.fill(dividerX, baseY - 1, dividerX + SEG_GAP, baseY + BAR_HEIGHT + 1,
                        DestinyHudStyle.withAlpha(0xEE05070B, alpha));

                int shieldX = dividerX + SEG_GAP;
                int shieldFill = Math.round(SHIELD_SEG_WIDTH * shieldRatio);
                if (shieldFill > 0) {
                    int bodyCol = DestinyHudStyle.withAlpha(DestinyHudStyle.SHIELD_BODY, alpha);
                    int edgeCol = DestinyHudStyle.withAlpha(DestinyHudStyle.SHIELD_EDGE, alpha);
                    g.fill(shieldX, baseY, shieldX + shieldFill, baseY + BAR_HEIGHT - 1, bodyCol);
                    g.fill(shieldX, baseY + BAR_HEIGHT - 1, shieldX + shieldFill, baseY + BAR_HEIGHT, edgeCol);

                    if (ClientCombatStateCache.playerShieldRegenerating()) {
                        int flashAlpha = 90 + Math.round(130 * pulse);
                        g.fill(shieldX, baseY, shieldX + shieldFill, baseY + BAR_HEIGHT,
                                DestinyHudStyle.setAlpha(0xFFFFFFFF, flashAlpha));
                    }
                }
            }

            // 4. 过载护盾 / 伤害吸收条（位于主条上方 2px）
            if (absorption > 0.01f) {
                float absRatio = Math.min(1.0f, absorption / maxHealth);
                int absW = Math.max(4, Math.round(TOTAL_WIDTH * absRatio));
                g.fill(baseX, baseY - 3, baseX + absW, baseY - 2,
                        DestinyHudStyle.withAlpha(DestinyHudStyle.OVERSHIELD_CYAN, alpha));
            }

            // 5. 右侧护甲菱形微标（接管原版护甲栏后保留精确护甲值反馈）
            int armor = player.getArmorValue();
            if (armor > 0) {
                int ax = baseX + TOTAL_WIDTH + 6;
                int ay = baseY + 2;
                DestinyHudStyle.drawDiamond(g, ax, ay, 3.2f,
                        DestinyHudStyle.withAlpha(0xFF9FB3C8, alpha),
                        DestinyHudStyle.withAlpha(0xFFE2ECF5, alpha));
                g.drawString(font, Integer.toString(armor), ax + 5, baseY - 1,
                        DestinyHudStyle.withAlpha(0xFFD6E2EE, alpha), true);
            }
        } finally {
            g.pose().popPose();
        }
    }

    private static int resolveHealthColor(Player player, boolean criticalState, float alpha) {
        if (player.hasEffect(MobEffects.WITHER)) {
            return DestinyHudStyle.withAlpha(0xFF8E44AD, alpha);
        }
        if (player.hasEffect(MobEffects.POISON)) {
            return DestinyHudStyle.withAlpha(0xFF6BD948, alpha);
        }
        if (criticalState) {
            return DestinyHudStyle.withAlpha(DestinyHudStyle.HEALTH_CRITICAL, alpha);
        }
        return DestinyHudStyle.withAlpha(DestinyHudStyle.VITALITY_WHITE, alpha);
    }

    private static void renderClassicShieldOnly(GuiGraphics g, Minecraft mc, ConfigSnapshot.HudSettings hud, float ratio) {
        int w = 120;
        int x = g.guiWidth() / 2 - w / 2 + hud.playerShieldHudXOffset();
        int y = Math.max(16, bossBarBottomY + 4) + hud.playerShieldHudYOffset();
        int fillW = Math.round(w * ratio);
        g.fill(x - 1, y - 1, x + w + 1, y + 5, DestinyHudStyle.SLATE_DEEP);
        g.fill(x, y, x + fillW, y + 4, DestinyHudStyle.SHIELD_EDGE);
        if (ClientCombatStateCache.playerShieldRegenerating() && (mc.gui.getGuiTicks() / 4) % 2 == 0) {
            g.fill(x, y, x + fillW, y + 4, 0xAAFFFFFF);
        }
    }
}
