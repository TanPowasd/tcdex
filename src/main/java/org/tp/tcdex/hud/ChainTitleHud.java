package org.tp.tcdex.hud;

import net.minecraft.client.Minecraft;
import net.minecraft.client.gui.Font;
import net.minecraft.client.gui.GuiGraphics;
import net.minecraft.network.chat.Component;
import net.minecraftforge.api.distmarker.Dist;
import net.minecraftforge.client.event.RenderGuiEvent;
import net.minecraftforge.eventbus.api.SubscribeEvent;
import net.minecraftforge.fml.common.Mod;
import org.tp.tcdex.Tcdex;
import org.tp.tcdex.network.ChainFeedbackPacket;

import java.util.ArrayList;
import java.util.Iterator;
import java.util.List;

/**
 * 连携反馈弹字（原神式大字）。
 *
 * <p>引爆档位名、二元组合名、破绽终结名在屏幕中上部弹出：
 * 弹性缩放入场 → 停留 → 淡出。由 {@link org.tp.tcdex.network.ChainFeedbackPacket} 推送。</p>
 */
@Mod.EventBusSubscriber(modid = Tcdex.MODID, bus = Mod.EventBusSubscriber.Bus.FORGE, value = Dist.CLIENT)
public final class ChainTitleHud {

    private static final class Title {
        final Component text;
        final int color;
        final int kind;
        final long bornMs;

        Title(Component text, int color, int kind, long bornMs) {
            this.text = text;
            this.color = color;
            this.kind = kind;
            this.bornMs = bornMs;
        }
    }

    private static final List<Title> QUEUE = new ArrayList<>();
    /** 单条弹字总时长（ms） */
    private static final long LIFETIME_MS = 2000;
    /** 入场动画时长（ms） */
    private static final long ENTER_MS = 160;
    /** 淡出时长（ms） */
    private static final long FADE_MS = 400;
    /** 同屏最多条数 */
    private static final int MAX_STACKED = 3;
    /** 条间距（px） */
    private static final int STACK_GAP = 22;

    private ChainTitleHud() {
    }

    /** 收到服务端推送（已在主线程 enqueueWork 中调用；上限防御异常高频推送） */
    public static void push(Component text, int color, int kind) {
        synchronized (QUEUE) {
            QUEUE.add(new Title(text, color, kind, System.currentTimeMillis()));
            while (QUEUE.size() > MAX_STACKED) {
                QUEUE.remove(0);
            }
        }
    }

    /** 切换世界/断线时清空 */
    public static void clear() {
        synchronized (QUEUE) {
            QUEUE.clear();
        }
    }

    @SubscribeEvent
    public static void onRender(RenderGuiEvent.Post event) {
        if (!org.tp.tcdex.Config.chainTitleHud || QUEUE.isEmpty()) {
            return;
        }
        GuiGraphics graphics = event.getGuiGraphics();
        Minecraft mc = Minecraft.getInstance();
        if (mc.player == null || mc.options.hideGui) {
            return;
        }
        Font font = mc.font;
        int centerX = graphics.guiWidth() / 2;
        int baseY = (int) (graphics.guiHeight() * 0.28);

        long now = System.currentTimeMillis();
        List<Title> snapshot;
        synchronized (QUEUE) {
            Iterator<Title> it = QUEUE.iterator();
            while (it.hasNext()) {
                if (now - it.next().bornMs > LIFETIME_MS) {
                    it.remove();
                }
            }
            snapshot = new ArrayList<>(QUEUE);
        }

        int index = 0;
        for (Title title : snapshot) {
            float age = now - title.bornMs;
            float alpha;
            float scale;
            if (age < ENTER_MS) {
                // 弹性入场：过冲到 1.12 再回落
                float t = age / ENTER_MS;
                scale = t < 0.7f ? 0.55f + t / 0.7f * 0.57f : 1.12f - (t - 0.7f) / 0.3f * 0.12f;
                alpha = Math.min(1.0f, t * 1.6f);
            } else {
                scale = 1.0f;
                float remain = LIFETIME_MS - age;
                alpha = remain < FADE_MS ? remain / FADE_MS : 1.0f;
            }

            // 档位/终结用大号字，组合名略小
            float size = title.kind == ChainFeedbackPacket.KIND_COMBO ? 1.35f : 1.7f;
            int argb = ((int) (alpha * 255) << 24) | (title.color & 0x00FFFFFF);
            int y = baseY + index * STACK_GAP;

            graphics.pose().pushPose();
            graphics.pose().translate(centerX, y, 0);
            graphics.pose().scale(scale * size, scale * size, 1.0f);
            // 阴影底 + 主体
            graphics.drawCenteredString(font, title.text, 1, 1, argb & 0xFF000000);
            graphics.drawCenteredString(font, title.text, 0, 0, argb);
            graphics.pose().popPose();
            index++;
        }
    }
}
