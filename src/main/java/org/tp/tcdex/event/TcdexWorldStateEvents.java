package org.tp.tcdex.event;

import net.minecraft.resources.ResourceKey;
import net.minecraft.server.level.ServerLevel;
import net.minecraft.world.entity.player.Player;
import net.minecraft.world.level.Level;
import net.minecraftforge.event.entity.player.PlayerEvent;
import net.minecraftforge.event.level.LevelEvent;
import net.minecraftforge.event.server.ServerStoppedEvent;
import net.minecraftforge.eventbus.api.SubscribeEvent;
import net.minecraftforge.fml.common.Mod;
import org.tp.tcdex.Tcdex;
import org.tp.tcdex.artifact.ArtifactManager;
import org.tp.tcdex.chain.ChainAreaManager;
import org.tp.tcdex.chain.ChainManager;
import org.tp.tcdex.chain.IPlayerChainData;
import org.tp.tcdex.chain.PlayerChainCapability;
import org.tp.tcdex.echo.ElementalEchoManager;
import org.tp.tcdex.element.ElementTraceManager;
import org.tp.tcdex.shield.PlayerShieldManager;

/**
 * 全局运行时状态生命周期管理。
 *
 * <p>TCDEX 有几张<b>服务端全局静态表</b>存放世界级临时状态（连携领域、元素残响、
 * 元素痕迹、玩家护盾回复速率缓存）。这些表原先只靠 tick 倒计时自然消退，
 * 于是出现两类问题：</p>
 *
 * <ul>
 *   <li><b>跨存档残留</b>：单人模式退出世界再新建（维度 key 相同，如
 *       {@code minecraft:overworld}）时，旧世界的风暴/裂隙/残响仍在表里，
 *       会在新世界继续伤害实体；</li>
 *   <li><b>状态泄漏</b>：卸载的维度不再 tick，其条目永久留在表中。</li>
 * </ul>
 *
 * <p>本类在维度卸载与服务端停止时统一清理，并在玩家死亡/换维度时重置连携焦点目标
 * （实体 id 会被复用，陈旧 id 可能解析到毫不相关的新实体）。</p>
 */
@Mod.EventBusSubscriber(modid = Tcdex.MODID, bus = Mod.EventBusSubscriber.Bus.FORGE)
public final class TcdexWorldStateEvents {

    private TcdexWorldStateEvents() {
    }

    /** 维度卸载：清理该维度的世界级临时状态 */
    @SubscribeEvent
    public static void onLevelUnload(LevelEvent.Unload event) {
        if (!(event.getLevel() instanceof ServerLevel serverLevel)) {
            return;
        }
        ResourceKey<Level> dimension = serverLevel.dimension();
        ChainAreaManager.clearDimension(dimension);
        ElementalEchoManager.clearDimension(dimension);
        ElementTraceManager.clearDimension(dimension);
    }

    /** 服务端已停止：清空全部全局静态状态，防止同进程下一个存档继承残留 */
    @SubscribeEvent
    public static void onServerStopped(ServerStoppedEvent event) {
        ChainAreaManager.clearAll();
        ElementalEchoManager.clearAll();
        ElementTraceManager.clearAll();
        PlayerShieldManager.clearCaches();
        ArtifactManager.clearCaches();
        ChainManager.clearChainChangeThrottle();
    }
    /**
     * 玩家死亡后重建实体（含结束战利品维度传送）：拷贝 capability 数据，
     * 但清空焦点目标——旧实体 id 在新生命里可能指向别的实体。
     */
    @SubscribeEvent
    public static void onPlayerClone(PlayerEvent.Clone event) {
        Player original = event.getOriginal();
        Player clone = event.getEntity();
        original.reviveCaps();
        PlayerChainCapability.get(original).ifPresent(from ->
                PlayerChainCapability.get(clone).ifPresent(to -> {
                    to.copyFrom(from);
                    if (event.isWasDeath()) {
                        // 死亡：连携链随之溃散，仅保留冷却语义之外的空状态
                        to.clearAll();
                    }
                    to.setFocusTargetEntityId(IPlayerChainData.NO_FOCUS);
                    to.setFocusTargetUuid(null);
                }));
        original.invalidateCaps();
    }

    /** 换维度：焦点目标必然失效（实体不跟随），立即清空 */
    @SubscribeEvent
    public static void onChangeDimension(PlayerEvent.PlayerChangedDimensionEvent event) {
        PlayerChainCapability.get(event.getEntity()).ifPresent(data -> {
            data.setFocusTargetEntityId(IPlayerChainData.NO_FOCUS);
            data.setFocusTargetUuid(null);
            data.clearFocusChain();
        });
    }

    /** 玩家登出：清掉以 UUID 为键的各类缓存 */
    @SubscribeEvent
    public static void onPlayerLoggedOut(PlayerEvent.PlayerLoggedOutEvent event) {
        java.util.UUID id = event.getEntity().getUUID();
        PlayerShieldManager.clearCache(id);
        ArtifactManager.clearCache(id);
        ChainManager.clearChainChangeThrottle(id);
    }
}
