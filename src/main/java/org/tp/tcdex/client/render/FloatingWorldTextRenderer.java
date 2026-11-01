package org.tp.tcdex.client.render;

import com.mojang.blaze3d.vertex.PoseStack;
import net.minecraft.client.Minecraft;
import net.minecraft.client.gui.Font;
import net.minecraft.client.multiplayer.ClientLevel;
import net.minecraft.resources.ResourceKey;
import net.minecraft.world.level.Level;
import net.minecraft.world.phys.Vec3;
import net.minecraftforge.client.event.RenderLevelStageEvent;
import org.joml.Quaternionf;
import org.tp.tcdex.core.config.ConfigSnapshot;
import org.tp.tcdex.state.client.ClientCombatStateCache;

import java.util.List;

/**
 * 世界空间 3D 浮动文字公告牌渲染器（纯客户端表现，无实体碰撞箱与跨维度泄漏负担）。
 */
public final class FloatingWorldTextRenderer {

    private static final long LIFETIME_MS = 2000;
    private static final long FADE_MS = 500;
    private static final float SCALE = 0.018f;
    private static final double RISE_BLOCKS = 0.5;

    private FloatingWorldTextRenderer() {
    }

    public static void onRenderLevelStage(RenderLevelStageEvent event) {
        if (event.getStage() != RenderLevelStageEvent.Stage.AFTER_PARTICLES
                || !ConfigSnapshot.get().hud().chainWorldTextHud()) {
            return;
        }
        Minecraft mc = Minecraft.getInstance();
        ClientLevel level = mc.level;
        if (level == null) {
            return;
        }

        long now = System.currentTimeMillis();
        List<ClientCombatStateCache.FloatingWorldText> snapshot =
                ClientCombatStateCache.snapshotFloatingTexts(now, LIFETIME_MS);
        if (snapshot.isEmpty()) {
            return;
        }

        ResourceKey<Level> currentDimension = level.dimension();
        Font font = mc.font;
        Vec3 cam = event.getCamera().getPosition();
        Quaternionf rotation = event.getCamera().rotation();
        PoseStack pose = event.getPoseStack();

        boolean drewAny = false;
        for (ClientCombatStateCache.FloatingWorldText entry : snapshot) {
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
            drewAny = true;
        }
        if (drewAny) {
            mc.renderBuffers().bufferSource().endBatch();
        }
    }
}
