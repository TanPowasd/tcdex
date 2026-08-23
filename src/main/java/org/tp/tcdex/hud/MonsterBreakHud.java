package org.tp.tcdex.hud;

import net.minecraft.client.Minecraft;
import net.minecraft.client.gui.Font;
import net.minecraft.client.gui.GuiGraphics;
import net.minecraft.network.chat.Component;
import net.minecraft.network.chat.TextColor;
import net.minecraft.world.entity.Entity;
import net.minecraft.world.entity.LivingEntity;
import net.minecraft.world.entity.player.Player;
import net.minecraft.world.phys.EntityHitResult;
import net.minecraft.world.phys.HitResult;
import net.minecraftforge.api.distmarker.Dist;
import net.minecraftforge.client.event.RenderGuiEvent;
import net.minecraftforge.client.event.RenderNameTagEvent;
import net.minecraftforge.event.TickEvent;
import net.minecraftforge.eventbus.api.SubscribeEvent;
import net.minecraftforge.fml.common.Mod;
import org.tp.tcdex.Config;
import org.tp.tcdex.Tcdex;
import org.tp.tcdex.element.Element;

import java.util.HashMap;
import java.util.Iterator;
import java.util.Map;
import org.tp.tcdex.element.ElementManager;

/**
 * 怪物失衡 / 破绽 / 元素适应 HUD（原创机制可视化）：
 * <ul>
 *   <li><b>准星量表</b>：瞄准目标时显示失衡进度条（绿 → 黄 → 红）；
 *       进入破绽后整条红金闪烁并显示「破绽!」</li>
 *   <li><b>名字标签</b>：破绽中的怪物追加红色 [破绽] 标记；
 *       某元素适应 ≥10% 时追加彩色 [抗X nn%] 标记（元素适应可视化）</li>
 * </ul>
 * 数据由 {@link org.tp.tcdex.network.MonsterCombatSyncPacket} 从服务端广播缓存。
 * 配置 {@code monsterBreakHud} 可关闭。
 */
@Mod.EventBusSubscriber(modid = Tcdex.MODID, bus = Mod.EventBusSubscriber.Bus.FORGE, value = Dist.CLIENT)
public class MonsterBreakHud {

    /** 名字标签显示抗性标记所需的最低适应值（0.10 = 抵抗 10%，约 5 次同元素命中） */
    private static final float ADAPT_TAG_THRESHOLD = 0.10f;

    /** 实体 id → 战斗状态（网络包缓存） */
    private static final Map<Integer, CombatInfo> CACHE = new HashMap<>();

    /** 失衡值（0~100）/ 破绽剩余 tick / 破绽来源元素 id / 元素适应表 */
    private record CombatInfo(float imbalance, int breakTicks, String breakElement, Map<Element, Float> adaptations) {

        /** 破绽来源元素（null = 无记录） */
        Element element() {
            return breakElement == null || breakElement.isEmpty()
                    ? null : org.tp.tcdex.element.ElementManager.parseElement(breakElement);
        }
    }

    private MonsterBreakHud() {
    }

    /** 网络包同步入口 */
    public static void onCombatSync(int entityId, float imbalance, int breakTicks,
                                    String breakElement, Map<Element, Float> adaptations) {
        boolean empty = imbalance <= 0 && breakTicks <= 0 && (adaptations == null || adaptations.isEmpty());
        if (empty) {
            CACHE.remove(entityId);
        } else {
            CACHE.put(entityId, new CombatInfo(Math.max(0f, imbalance), Math.max(0, breakTicks),
                    breakElement, adaptations == null ? Map.of() : adaptations));
        }
    }

    // ===== 名字标签：[破绽] / [抗X nn%] =====

    @SubscribeEvent
    public static void onRenderNameTag(RenderNameTagEvent event) {
        if (!Config.monsterBreakHud) {
            return;
        }
        Entity entity = event.getEntity();
        if (!(entity instanceof LivingEntity living) || living instanceof Player) {
            return;
        }
        CombatInfo info = CACHE.get(living.getId());
        if (info == null) {
            return;
        }
        Component suffix = event.getContent().copy();
        if (info.breakTicks() > 0) {
            // 破绽中：[破绽] 标记按破绽类型取色（动能破绽为灰色，其余为其元素色）
            Element src = info.element();
            int tagColor = src != null ? src.getColor() : 0xFFFF5040;
            suffix = suffix.copy().append(Component.literal(" [")
                    .append(Component.translatable("hud.tcdex.break")
                            .withStyle(style -> style.withColor(TextColor.fromRgb(tagColor))))
                    .append(Component.literal("]")));
        } else {
            // 未破绽：显示最高的元素适应（≥ 阈值才有标记）
            Map.Entry<Element, Float> top = null;
            for (Map.Entry<Element, Float> entry : info.adaptations().entrySet()) {
                if (entry.getValue() >= ADAPT_TAG_THRESHOLD && (top == null || entry.getValue() > top.getValue())) {
                    top = entry;
                }
            }
            if (top != null) {
                // lambda 只能捕获终态变量，先提取
                Element adaptElement = top.getKey();
                int pct = Math.round(top.getValue() * 100);
                suffix = suffix.copy().append(Component.literal(" [")
                        .append(Component.translatable("hud.tcdex.resist",
                                Component.translatable("modifier.tcdex.elemental.element." + adaptElement.getId())
                                        .withStyle(style -> style.withColor(TextColor.fromRgb(adaptElement.getColor()))),
                                pct))
                        .append(Component.literal("]")));
            }
        }
        event.setContent(suffix);
    }

    // ===== 准星量表 =====

    @SubscribeEvent
    public static void onRenderHud(RenderGuiEvent.Post event) {
        if (!Config.monsterBreakHud) {
            return;
        }
        Minecraft mc = Minecraft.getInstance();
        if (mc.player == null || mc.options.hideGui || mc.hitResult == null) {
            return;
        }
        HitResult hit = mc.hitResult;
        if (!(hit instanceof EntityHitResult entityHit) || !(entityHit.getEntity() instanceof LivingEntity living)
                || living instanceof Player || !living.isAlive()) {
            return;
        }
        CombatInfo info = CACHE.get(living.getId());
        if (info == null || (info.imbalance() <= 0 && info.breakTicks() <= 0)) {
            return;
        }

        GuiGraphics graphics = event.getGuiGraphics();
        Font font = mc.font;
        var window = event.getWindow();
        int barWidth = 90;
        int barHeight = 4;
        int x = window.getGuiScaledWidth() / 2 - barWidth / 2;
        int y = window.getGuiScaledHeight() / 2 + 22; // 护盾条(+16)之下、元素附着列表(+28)之上

        graphics.fill(x - 1, y - 1, x + barWidth + 1, y + barHeight + 1, 0xAA000000);

        if (info.breakTicks() > 0) {
            // 破绽中：元素色与白色交替闪烁 + 「破绽!」（动能破绽为灰色）
            Element src = info.element();
            int baseColor = src != null ? src.getColor() : 0xFFB8B8B8;
            boolean flash = (mc.gui.getGuiTicks() / 4) % 2 == 0;
            graphics.fill(x, y, x + barWidth, y + barHeight, flash ? 0xFFFFFFFF : baseColor);
            graphics.drawCenteredString(font, Component.translatable("hud.tcdex.break"),
                    window.getGuiScaledWidth() / 2, y - 11, baseColor);
        } else {
            float ratio = Math.max(0f, Math.min(1f, info.imbalance() / 100f));
            if (ratio > 0) {
                graphics.fill(x, y, x + (int) (barWidth * ratio), y + barHeight, imbalanceColor(ratio));
            }
        }
    }

    /** 失衡条颜色：绿 → 黄 → 红 */
    private static int imbalanceColor(float ratio) {
        if (ratio < 0.5f) {
            return lerpColor(0xFF5FD75A, 0xFFFFC93C, ratio / 0.5f);
        }
        return lerpColor(0xFFFFC93C, 0xFFFF4646, (ratio - 0.5f) / 0.5f);
    }

    private static int lerpColor(int a, int b, float t) {
        int ar = (a >> 16) & 0xFF, ag = (a >> 8) & 0xFF, ab = a & 0xFF;
        int br = (b >> 16) & 0xFF, bg = (b >> 8) & 0xFF, bb = b & 0xFF;
        int r = (int) (ar + (br - ar) * t);
        int g = (int) (ag + (bg - ag) * t);
        int bl = (int) (ab + (bb - ab) * t);
        return 0xFF000000 | (r << 16) | (g << 8) | bl;
    }

    /** 惰性清理：移除已不存在的实体缓存（每帧遍历，缓存通常很小） */
    @SubscribeEvent
    public static void onClientTick(TickEvent.ClientTickEvent event) {
        if (event.phase != TickEvent.Phase.END) {
            return;
        }
        Minecraft mc = Minecraft.getInstance();
        if (mc.level == null) {
            CACHE.clear();
            return;
        }
        Iterator<Map.Entry<Integer, CombatInfo>> it = CACHE.entrySet().iterator();
        while (it.hasNext()) {
            Map.Entry<Integer, CombatInfo> entry = it.next();
            if (mc.level.getEntity(entry.getKey()) == null) {
                it.remove();
            }
        }
    }
}
