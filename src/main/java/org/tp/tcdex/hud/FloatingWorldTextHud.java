package org.tp.tcdex.hud;

import com.mojang.blaze3d.vertex.PoseStack;
import net.minecraft.client.Minecraft;
import net.minecraft.client.gui.Font;
import net.minecraft.client.multiplayer.ClientLevel;
import net.minecraft.network.chat.Component;
import net.minecraft.resources.ResourceKey;
import net.minecraft.world.level.Level;
import net.minecraft.world.phys.Vec3;
import net.minecraftforge.api.distmarker.Dist;
import net.minecraftforge.client.event.RenderLevelStageEvent;
import net.minecraftforge.eventbus.api.SubscribeEvent;
import net.minecraftforge.fml.common.Mod;
import org.joml.Quaternionf;
import org.tp.tcdex.Config;
import org.tp.tcdex.Tcdex;

import java.util.ArrayDeque;
import java.util.ArrayList;
import java.util.Deque;
import java.util.Iterator;
import java.util.List;

/**
 * 世界空间浮动文字渲染（客户端）。
 *
 * <p>由 {@link org.tp.tcdex.network.WorldFloatingTextPacket} 推送，在 LevelStage 阶段
 * 以公告牌方式绘制（始终面向相机），存活约 2 秒并在末段淡出、缓慢上浮。
 * 纯客户端表现——不生成实体，无碰撞箱与跨维度清理负担。</p>
 *
 * <p><b>队列有上限</b>（{@link #MAX_ENTRIES}）：这是一个由服务端推送驱动的客户端队列，
 * 恶意/异常服务端可以无限推送浮动文字把客户端内存与帧率拖死。超出上限时丢弃最旧条目。</p>
 */
@Mod.EventBusSubscriber(modid = Tcdex.MODID, bus = Mod.EventBusSubscriber.Bus.FORGE, value = Dist.CLIENT)
public final class FloatingWorldTextHud {

    private record Entry(ResourceKey<Level> dimension, double x, double y, double z,
                         Component text, long bornMs) {
    }

    /** 单条存活时长（ms） */
    private static final long LIFETIME_MS = 2000;
    /** 末段淡出时长（ms） */
    private static final long FADE_MS = 500;
    /** 文字缩放（世界单位 → 像素） */
    private static final float SCALE = 0.025f;
    /** 存活期内总上浮高度（格） */
    private static final double RISE_BLOCKS = 0.5;
    /** 队列上限：抵御异常/恶意的高频推送 */
    private static final int MAX_ENTRIES = 64;

    private static final Deque<Entry> ENTRIES = new ArrayDeque<>();

    private FloatingWorldTextHud() {
    }

    /** 收到服务端推送（已在主线程 enqueueWork 中调用） */
    public static void add(ResourceKey<Level> dimension, double x, double y, double z, Component text) {
        synchronized (ENTRIES) {
            ENTRIES.addLast(new Entry(dimension, x, y, z, text, System.currentTimeMillis()));
            while (ENTRIES.size() > MAX_ENTRIES) {
                ENTRIES.pollFirst();
            }
        }
    }

    /** 切换世界/断线时清空 */
    public static void clear() {
        synchronized (ENTRIES) {
            ENTRIES.clear();
        }
    }

    @SubscribeEvent
    public static void onRenderLevelStage(RenderLevelStageEvent event) {
        if (event.getStage() != RenderLevelStageEvent.Stage.AFTER_PARTICLES || !Config.chainWorldTextHud) {
            return;
        }
        Minecraft mc = Minecraft.getInstance();
        ClientLevel level = mc.level;
        if (level == null) {
            clear();
            return;
        }

        long now = System.currentTimeMillis();
        List<Entry> snapshot;
        synchronized (ENTRIES) {
            Iterator<Entry> it = ENTRIES.iterator();
            while (it.hasNext()) {
                if (now - it.next().bornMs() > LIFETIME_MS) {
                    it.remove();
                }
            }
            if (ENTRIES.isEmpty()) {
                return;
            }
            snapshot = new ArrayList<>(ENTRIES);
        }

        ResourceKey<Level> currentDimension = level.dimension();
        Font font = mc.font;
        Vec3 cam = event.getCamera().getPosition();
        Quaternionf rotation = event.getCamera().rotation();
        PoseStack pose = event.getPoseStack();

        for (Entry entry : snapshot) {
            // 维度用 equals 比较：ResourceKey 通常是内部化的，但依赖引用相等是脆弱假设
            if (!entry.dimension().equals(currentDimension)) {
                continue;
            }
            float age = now - entry.bornMs();
            float progress = Math.min(1.0f, age / (float) LIFETIME_MS);
            float alpha = age > LIFETIME_MS - FADE_MS
                    ? Math.max(0.0f, (LIFETIME_MS - age) / (float) FADE_MS)
                    : 1.0f;
            int alphaBits = (int) (alpha * 255.0f) << 24;

            pose.pushPose();
            pose.translate(entry.x() - cam.x,
                    entry.y() - cam.y + RISE_BLOCKS * progress,
                    entry.z() - cam.z);
            pose.mulPose(rotation);
            pose.scale(-SCALE, -SCALE, SCALE);

            float halfWidth = font.width(entry.text()) / 2.0f;
            font.drawInBatch(entry.text(), -halfWidth, 0, alphaBits | 0x00FFFFFF,
                    false, pose.last().pose(), mc.renderBuffers().bufferSource(),
                    Font.DisplayMode.SEE_THROUGH, alphaBits & 0x60000000, 0xF000F0);
            pose.popPose();
        }
        mc.renderBuffers().bufferSource().endBatch();
    }
}
