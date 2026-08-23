package org.tp.tcdex.hud;

import net.minecraft.client.Minecraft;
import net.minecraft.client.gui.Font;
import net.minecraft.client.multiplayer.ClientLevel;
import net.minecraft.network.chat.Component;
import net.minecraft.resources.ResourceKey;
import net.minecraft.util.Mth;
import net.minecraft.world.level.Level;
import net.minecraft.world.phys.Vec3;
import net.minecraftforge.api.distmarker.Dist;
import net.minecraftforge.client.event.RenderLevelStageEvent;
import net.minecraftforge.eventbus.api.SubscribeEvent;
import net.minecraftforge.fml.common.Mod;
import com.mojang.blaze3d.vertex.PoseStack;
import org.tp.tcdex.Tcdex;
import org.joml.Quaternionf;

import java.util.ArrayList;
import java.util.Iterator;
import java.util.List;

/**
 * 世界空间浮动文字渲染（v2.2，客户端）。
 *
 * <p>由 {@link org.tp.tcdex.network.WorldFloatingTextPacket} 推送，
 * 在 LevelStage 渲染阶段以公告牌方式绘制（始终面向相机），带半透明底色，
 * 存活约 2 秒并在末段淡出。纯客户端表现——不生成任何实体，
 * 无碰撞箱、无跨维度清理负担。</p>
 */
@Mod.EventBusSubscriber(modid = Tcdex.MODID, bus = Mod.EventBusSubscriber.Bus.FORGE, value = Dist.CLIENT)
public final class FloatingWorldTextHud {

    private record Entry(ResourceKey<Level> dimension, double x, double y, double z, Component text, long bornMs) {
    }

    /** 单条存活时长（ms） */
    private static final long LIFETIME_MS = 2000;
    /** 末段淡出时长（ms） */
    private static final long FADE_MS = 500;
    /** 文字缩放（世界单位 → 像素） */
    private static final float SCALE = 0.025f;

    private static final List<Entry> ENTRIES = new ArrayList<>();

    private FloatingWorldTextHud() {
    }

    /** 收到服务端推送（网络线程 enqueueWork 调用） */
    public static void add(ResourceKey<Level> dimension, double x, double y, double z, Component text) {
        synchronized (ENTRIES) {
            ENTRIES.add(new Entry(dimension, x, y, z, text, System.currentTimeMillis()));
        }
    }

    @SubscribeEvent
    public static void onRenderLevelStage(RenderLevelStageEvent event) {
        if (event.getStage() != RenderLevelStageEvent.Stage.AFTER_PARTICLES) {
            return;
        }
        if (!org.tp.tcdex.Config.chainWorldTextHud) {
            return;
        }
        List<Entry> snapshot;
        long now = System.currentTimeMillis();
        synchronized (ENTRIES) {
            Iterator<Entry> it = ENTRIES.iterator();
            while (it.hasNext()) {
                if (now - it.next().bornMs > LIFETIME_MS) {
                    it.remove();
                }
            }
            snapshot = new ArrayList<>(ENTRIES);
        }
        if (snapshot.isEmpty()) {
            return;
        }

        ClientLevel level = Minecraft.getInstance().level;
        if (level == null) {
            return;
        }
        ResourceKey<Level> currentDimension = level.dimension();
        // 只渲染当前维度的文字：用位置到相机的距离粗筛不可行（跨维度坐标可能恰好近），
        // 因此包只在同维度附近广播；此处无需额外维度校验。

        Minecraft mc = Minecraft.getInstance();
        Font font = mc.font;
        Vec3 cam = event.getCamera().getPosition();
        PoseStack pose = event.getPoseStack();

        for (Entry entry : snapshot) {
            if (entry.dimension() != currentDimension) {
                continue;
            }
            float age = now - entry.bornMs();
            float alpha = age > LIFETIME_MS - FADE_MS
                    ? Math.max(0.0f, (LIFETIME_MS - age) / (float) FADE_MS)
                    : 1.0f;
            int argb = ((int) (alpha * 255.0f) << 24);

            pose.pushPose();
            pose.translate(entry.x() - cam.x, entry.y() - cam.y, entry.z() - cam.z);
            // 公告牌：面向相机
            Quaternionf rotation = event.getCamera().rotation();
            pose.mulPose(rotation);
            pose.scale(-SCALE, -SCALE, SCALE);

            float halfWidth = font.width(entry.text()) / 2.0f;
            font.drawInBatch(entry.text(), -halfWidth, 0, argb | 0x00FFFFFF,
                    false, pose.last().pose(), mc.renderBuffers().bufferSource(),
                    Font.DisplayMode.SEE_THROUGH, argb & 0x60000000, 0xF000F0);
            pose.popPose();
        }
        mc.renderBuffers().bufferSource().endBatch();
    }

    /** 工具方法保留：线性插值（未来平滑上浮动画用） */
    @SuppressWarnings("unused")
    private static float lerp(float a, float b, float t) {
        return Mth.lerp(t, a, b);
    }
}
