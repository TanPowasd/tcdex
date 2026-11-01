package org.tp.tcdex.client.hud;

import net.minecraft.client.Minecraft;
import net.minecraft.client.gui.Font;
import net.minecraft.client.gui.GuiGraphics;
import net.minecraft.network.chat.Component;
import net.minecraft.network.chat.MutableComponent;
import net.minecraft.network.chat.TextColor;
import net.minecraft.world.entity.Entity;
import net.minecraft.world.entity.LivingEntity;
import net.minecraft.world.entity.player.Player;
import net.minecraft.world.phys.EntityHitResult;
import net.minecraft.world.phys.HitResult;
import net.minecraftforge.client.event.RenderGuiEvent;
import net.minecraftforge.client.event.RenderNameTagEvent;
import org.tp.tcdex.api.element.Element;
import org.tp.tcdex.api.element.ElementRegistry;
import org.tp.tcdex.core.config.ConfigSnapshot;
import org.tp.tcdex.domain.element.ElementResistanceService;
import org.tp.tcdex.domain.light.WorldLightField;
import org.tp.tcdex.state.client.ClientCombatStateCache;

import java.util.ArrayList;
import java.util.List;
import java.util.Locale;
import java.util.Map;

/**
 * 命运2 风格准星敌方战斗员 / 勇士级血盾失衡面板与头顶名牌扩展（{@code MonsterTargetOverlay}）。
 * <ul>
 *   <li>根据玩家与怪物的光等压制差动态着色菱形光等标（平级鎏金 / 高危琥珀 / 越级骷髅红）；</li>
 *   <li>精英高血量目标自动切换命运2「黄血条（Major/Boss）」样式，普通目标为命运2 猩红血条；</li>
 *   <li>护盾置顶包裹、失衡垫底推进，打入破绽态时绘制命运2 标志性空心菱形终结技准星标记；</li>
 *   <li>元素附着以紧凑横向菱形徽章并排展示，1.0x 原生像素清晰无断笔。</li>
 * </ul>
 */
public final class MonsterTargetOverlay {

    private static final float ADAPT_TAG_THRESHOLD = 0.10f;
    private static final int BAR_WIDTH = 104;
    private static final int HEALTH_HEIGHT = 4;

    private record AuraChip(Element element, String text, int width) {}

    private MonsterTargetOverlay() {
    }

    public static void onRenderNameTag(RenderNameTagEvent event) {
        Entity entity = event.getEntity();
        if (!(entity instanceof LivingEntity living) || living instanceof Player) {
            return;
        }
        ConfigSnapshot.HudSettings hud = ConfigSnapshot.get().hud();
        MutableComponent suffix = null;

        // 1. 命运2 光等压制色标（✦25）
        if (ElementResistanceService.isMonster(living)) {
            int mobLight = WorldLightField.getMonsterLightLevel(living);
            int deltaColor = resolveLightDeltaColor(mobLight, LightLevelOverlay.cachedAttackLight()) & 0x00FFFFFF;
            suffix = ensureSuffix(suffix);
            suffix.append(Component.literal(" ✦" + mobLight)
                    .withStyle(s -> s.withColor(TextColor.fromRgb(deltaColor))));
        }

        int entityId = living.getId();

        // 2. 元素护盾标签
        if (hud.monsterShieldHud()) {
            ClientCombatStateCache.MonsterShieldInfo shieldInfo = ClientCombatStateCache.getMonsterShield(entityId);
            if (shieldInfo != null && shieldInfo.amount() > 0.0f) {
                Element shieldEl = ElementRegistry.getElement(shieldInfo.elementId());
                if (shieldEl != null) {
                    suffix = ensureSuffix(suffix);
                    suffix.append(Component.literal(" [")
                            .append(coloredElementName(shieldEl))
                            .append(Component.literal("盾]")));
                }
            }
        }

        // 3. 元素附着简明单字标签
        if (hud.monsterAuraHud()) {
            Map<String, Float> auras = ClientCombatStateCache.getMonsterAuras(entityId);
            if (!auras.isEmpty()) {
                MutableComponent auraPart = Component.literal(" [");
                boolean first = true;
                for (String elementId : auras.keySet()) {
                    Element auraEl = ElementRegistry.getElement(elementId);
                    if (auraEl == null) {
                        continue;
                    }
                    if (!first) {
                        auraPart.append("·");
                    }
                    first = false;
                    auraPart.append(Component.literal(DestinyHudStyle.elementSigil(auraEl))
                            .withStyle(s -> s.withColor(TextColor.fromRgb(auraEl.color() & 0x00FFFFFF))));
                }
                if (!first) {
                    auraPart.append("]");
                    suffix = ensureSuffix(suffix);
                    suffix.append(auraPart);
                }
            }
        }

        // 4. 破绽 / 元素适应标签
        if (hud.monsterBreakHud()) {
            ClientCombatStateCache.MonsterCombatInfo combat = ClientCombatStateCache.getMonsterCombat(entityId);
            if (combat != null) {
                if (combat.breakTicks() > 0) {
                    Element src = ElementRegistry.getElement(combat.breakElementId());
                    int tagColor = src != null ? (src.color() & 0x00FFFFFF) : 0xFFFFD966;
                    suffix = ensureSuffix(suffix);
                    suffix.append(Component.literal(" ❖")
                            .append(Component.translatable("hud.tcdex.break"))
                            .withStyle(style -> style.withColor(TextColor.fromRgb(tagColor))));
                } else {
                    Map.Entry<Element, Float> top = null;
                    for (Map.Entry<Element, Float> entry : combat.adaptations().entrySet()) {
                        if (entry.getValue() >= ADAPT_TAG_THRESHOLD
                                && (top == null || entry.getValue() > top.getValue())) {
                            top = entry;
                        }
                    }
                    if (top != null) {
                        Element adaptElement = top.getKey();
                        int pct = Math.round(top.getValue() * 100.0f);
                        suffix = ensureSuffix(suffix);
                        suffix.append(Component.literal(" [")
                                .append(Component.translatable("hud.tcdex.resist",
                                        coloredElementName(adaptElement), pct))
                                .append(Component.literal("]")));
                    }
                }
            }
        }

        if (suffix != null) {
            event.setContent(event.getContent().copy().append(suffix));
        }
    }

    public static void render(RenderGuiEvent.Post event) {
        ConfigSnapshot.HudSettings hud = ConfigSnapshot.get().hud();
        if (!hud.monsterShieldHud() && !hud.monsterBreakHud() && !hud.monsterAuraHud()) {
            return;
        }
        Minecraft mc = Minecraft.getInstance();
        if (mc.player == null || mc.options.hideGui) {
            return;
        }
        LivingEntity living = DestinyHudStyle.pickCrosshairLiving(mc, 24.0);
        if (living == null) {
            return;
        }

        GuiGraphics g = event.getGuiGraphics();
        Font font = mc.font;
        int centerX = g.guiWidth() / 2;
        int centerY = g.guiHeight() / 2;
        int barX = centerX - BAR_WIDTH / 2;
        int curY = centerY + 22;
        int entityId = living.getId();

        long nowMs = System.currentTimeMillis();
        float pulse = 0.5f + 0.5f * (float) Math.sin(nowMs * 0.015);

        ClientCombatStateCache.MonsterShieldInfo shieldInfo = hud.monsterShieldHud()
                ? ClientCombatStateCache.getMonsterShield(entityId) : null;
        ClientCombatStateCache.MonsterCombatInfo combat = hud.monsterBreakHud()
                ? ClientCombatStateCache.getMonsterCombat(entityId) : null;
        boolean broken = combat != null && combat.breakTicks() > 0;

        g.pose().pushPose();
        g.pose().translate(0.0f, 0.0f, 245.0f);
        try {
            // 1. 破绽终结技空心菱形准星标记（命运2 Finisher Reticle）
            if (broken) {
                float finRadius = 6.2f + 1.2f * pulse;
                int finCol = DestinyHudStyle.setAlpha(DestinyHudStyle.SUPER_GOLD_BRIGHT, 190 + Math.round(65 * pulse));
                DestinyHudStyle.drawHollowDiamond(g, centerX, centerY - 12.0f, finRadius, 1.3f, finCol);
                DestinyHudStyle.fillDiamondRaw(g, centerX, centerY - 12.0f, 2.0f, 0xFFFFFFFF);
            }

            // 2. 顶部名牌栏：命运2 菱形光等徽章 + 目标名称（1.0x 原生锐度）
            int headerY = curY - 10;
            int textStartX = barX;
            if (ElementResistanceService.isMonster(living)) {
                int mobLight = WorldLightField.getMonsterLightLevel(living);
                int deltaCol = resolveLightDeltaColor(mobLight, LightLevelOverlay.cachedAttackLight());
                DestinyHudStyle.drawDiamond(g, barX + 3.5f, headerY + 4.0f, 3.2f, deltaCol, 0xEEFFFFFF);
                String lvlStr = Integer.toString(mobLight);
                g.drawString(font, lvlStr, barX + 8, headerY, deltaCol, true);
                textStartX = barX + 8 + font.width(lvlStr) + 4;
            }
            int availNameW = Math.max(24, barX + BAR_WIDTH - textStartX - (broken ? 28 : 0));
            String mobName = font.plainSubstrByWidth(living.getDisplayName().getString(), availNameW);
            g.drawString(font, mobName, textStartX, headerY, 0xFFF2F7FC, true);

            if (broken) {
                Component breakTag = Component.translatable("hud.tcdex.break");
                int bw = font.width(breakTag);
                g.drawString(font, breakTag, barX + BAR_WIDTH - bw, headerY, DestinyHudStyle.SUPER_GOLD_BRIGHT, true);
            }

            // 3. 元素护盾顶条（命运2 护盾外裹条 + 右侧元素单字小徽标）
            if (shieldInfo != null && shieldInfo.amount() > 0.0f) {
                Element shEl = ElementRegistry.getElement(shieldInfo.elementId());
                if (shEl != null) {
                    float maxSh = Math.max(1.0f, living.getMaxHealth() * 0.5f);
                    float shRatio = Math.max(0.0f, Math.min(1.0f, shieldInfo.amount() / maxSh));
                    int shFill = Math.round(BAR_WIDTH * shRatio);
                    int shColor = 0xFF000000 | (shEl.color() & 0x00FFFFFF);

                    g.fill(barX - 1, curY - 1, barX + BAR_WIDTH + 1, curY + 3, DestinyHudStyle.SLATE_DEEP);
                    if (shFill > 0) {
                        g.fill(barX, curY, barX + shFill, curY + 2, shColor);
                    }
                    String shSigil = DestinyHudStyle.elementSigil(shEl);
                    g.drawString(font, shSigil, barX + BAR_WIDTH + 4, curY - 3, shColor, true);
                    curY += 3;
                }
            }

            // 4. 命运2 主血条（高血量精英自动呈命运2 黄色 Major/Boss 血条）
            float maxHp = Math.max(1.0f, living.getMaxHealth());
            float hpRatio = Math.max(0.0f, Math.min(1.0f, living.getHealth() / maxHp));
            int hpFill = Math.round(BAR_WIDTH * hpRatio);
            boolean majorOrBoss = maxHp >= 80.0f;
            int hpColor = majorOrBoss ? DestinyHudStyle.BOSS_GOLD : DestinyHudStyle.COMBATANT_RED;

            g.fill(barX - 1, curY - 1, barX + BAR_WIDTH + 1, curY + HEALTH_HEIGHT + 1, DestinyHudStyle.SLATE_DEEP);
            DestinyHudStyle.drawBorder(g, barX - 1, curY - 1, BAR_WIDTH + 2, HEALTH_HEIGHT + 2,
                    broken ? DestinyHudStyle.SUPER_GOLD : DestinyHudStyle.BORDER_STEEL);
            if (hpFill > 0) {
                g.fill(barX, curY, barX + hpFill, curY + HEALTH_HEIGHT, hpColor);
                g.fill(barX, curY, barX + hpFill, curY + 1, 0x55FFFFFF);
            }
            curY += HEALTH_HEIGHT + 2;

            // 5. 命运2 勇士失衡 / 眩晕破绽条
            if (combat != null && (combat.imbalance() > 0.0f || broken)) {
                g.fill(barX, curY, barX + BAR_WIDTH, curY + 2, DestinyHudStyle.SLATE_DEEP);
                if (broken) {
                    int flashCol = (mc.gui.getGuiTicks() / 4) % 2 == 0 ? 0xFFFFFFFF : DestinyHudStyle.SUPER_GOLD;
                    g.fill(barX, curY, barX + BAR_WIDTH, curY + 2, flashCol);
                } else {
                    float imbRatio = Math.max(0.0f, Math.min(1.0f, combat.imbalance() / 100.0f));
                    int imbW = Math.round(BAR_WIDTH * imbRatio);
                    if (imbW > 0) {
                        int imbCol = imbRatio > 0.7f ? DestinyHudStyle.SUPER_GOLD : 0xFFD0DCE8;
                        g.fill(barX, curY, barX + imbW, curY + 2, imbCol);
                    }
                }
                curY += 4;
            } else {
                curY += 1;
            }

            // 6. 横向元素附着菱形徽章排（1.0x 清晰单字 + 附着量）
            if (hud.monsterAuraHud()) {
                Map<String, Float> auras = ClientCombatStateCache.getMonsterAuras(entityId);
                if (!auras.isEmpty()) {
                    List<AuraChip> chips = new ArrayList<>(4);
                    int totalW = 0;
                    for (Map.Entry<String, Float> entry : auras.entrySet()) {
                        Element el = ElementRegistry.getElement(entry.getKey());
                        if (el == null || entry.getValue() <= 0.01f) {
                            continue;
                        }
                        String txt = String.format(Locale.ROOT, "%s %.1f",
                                DestinyHudStyle.elementSigil(el), entry.getValue());
                        int cw = 8 + font.width(txt);
                        chips.add(new AuraChip(el, txt, cw));
                        totalW += cw;
                        if (chips.size() >= 4) {
                            break;
                        }
                    }
                    if (!chips.isEmpty()) {
                        totalW += (chips.size() - 1) * 6;
                        int chipX = centerX - totalW / 2;
                        for (AuraChip chip : chips) {
                            int col = 0xFF000000 | (chip.element().color() & 0x00FFFFFF);
                            DestinyHudStyle.fillDiamondRaw(g, chipX + 3.0f, curY + 4.0f, 2.8f, col);
                            g.drawString(font, chip.text(), chipX + 7, curY, col, true);
                            chipX += chip.width() + 6;
                        }
                    }
                }
            }
        } finally {
            g.pose().popPose();
        }
    }

    private static int resolveLightDeltaColor(int monsterLight, int playerAttackLight) {
        if (playerAttackLight <= 0) {
            return DestinyHudStyle.POWER_GOLD;
        }
        int delta = monsterLight - playerAttackLight;
        if (delta >= 10) {
            return DestinyHudStyle.HEALTH_CRITICAL;
        }
        if (delta >= 4) {
            return 0xFFFF9F1C;
        }
        if (delta <= -8) {
            return 0xFFB8C7D6;
        }
        return DestinyHudStyle.POWER_GOLD;
    }

    private static MutableComponent ensureSuffix(MutableComponent current) {
        return current != null ? current : Component.empty();
    }

    private static MutableComponent coloredElementName(Element element) {
        return Component.translatable("modifier.tcdex.elemental.element." + element.id())
                .withStyle(style -> style.withColor(TextColor.fromRgb(element.color() & 0x00FFFFFF)));
    }
}
