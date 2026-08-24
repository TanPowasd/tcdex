package org.tp.tcdex;

import com.mojang.logging.LogUtils;
import net.minecraftforge.common.MinecraftForge;
import net.minecraftforge.event.server.ServerStartingEvent;
import net.minecraftforge.event.server.ServerStoppingEvent;
import net.minecraftforge.eventbus.api.IEventBus;
import net.minecraftforge.eventbus.api.SubscribeEvent;
import net.minecraftforge.fml.ModLoadingContext;
import net.minecraftforge.fml.common.Mod;
import net.minecraftforge.fml.config.ModConfig;
import net.minecraftforge.fml.event.lifecycle.FMLCommonSetupEvent;
import net.minecraftforge.fml.javafmlmod.FMLJavaModLoadingContext;
import org.slf4j.Logger;
import org.tp.tcdex.effect.TcdexEffects;
import org.tp.tcdex.network.PacketHandler;

/**
 * TCDEX（原命）模组入口。
 *
 * <p>负责网络通道、客户端按键、联动 Add 包、药水效果、物品与配置的注册，
 * 并在 commonSetup 阶段加载 config 下的 JSON 扩展（元素 / 连携 / 精通树）。</p>
 */
@Mod(Tcdex.MODID)
public class Tcdex {

    /** 模组 id，需与 META-INF/mods.toml 中的 modId 一致 */
    public static final String MODID = "tcdex";

    private static final Logger LOGGER = LogUtils.getLogger();

    public Tcdex() {
        IEventBus modEventBus = FMLJavaModLoadingContext.get().getModEventBus();

        // 注册网络通道（护盾同步等）
        PacketHandler.register();

        // 客户端：超越激活按键 + 元素爆发按键（玩家基础机制，非词条）
        if (net.minecraftforge.fml.loading.FMLEnvironment.dist == net.minecraftforge.api.distmarker.Dist.CLIENT) {
            org.tp.tcdex.transcendence.TranscendenceKeybind.register();
            org.tp.tcdex.energy.ElementBurstKeybind.register();
            org.tp.tcdex.chain.ChainKeybind.register();
        }

        // 所有外部 mod 联动 add 包（Tinkers / 冰火 / 铁魔法 / JEI 等）
        org.tp.tcdex.integration.IntegrationManager.init(modEventBus);

        // 注册自定义药水效果（吞噬等）
        TcdexEffects.register(modEventBus);

        // 注册 commonSetup、物品与创造模式页签
        modEventBus.addListener(this::commonSetup);
        ModItems.registerItems(modEventBus);
        ModCreativeModeTabs.registerCreativeModeTabs(modEventBus);

        // 订阅服务端生命周期事件
        MinecraftForge.EVENT_BUS.register(this);

        // 注册 config/tcdex-common.toml
        ModLoadingContext.get().registerConfig(ModConfig.Type.COMMON, Config.SPEC);
    }

    private void commonSetup(final FMLCommonSetupEvent event) {
        // 加载 config/tcdex-chain/*.json 简易元素链
        org.tp.tcdex.chain.ChainJsonLoader.loadAll();
        // 加载 config/tcdex-elements/*.json 自定义元素
        org.tp.tcdex.element.CustomElementJsonLoader.loadAll();
        // 加载 config/tcdex-mastery/*.json 自定义精通树
        org.tp.tcdex.mastery.MasteryJsonLoader.loadAll();

        org.tp.tcdex.integration.IntegrationManager.fireCommonSetup(event);

        LOGGER.info("TCDEX common setup 完成：JSON 扩展（元素/连携/精通树）已加载，活跃联动 Add 包 {} 个",
                org.tp.tcdex.api.TcdexIntegrationRegistry.getActive().size());
    }

    @SubscribeEvent
    public void onServerStarting(ServerStartingEvent event) {
        org.tp.tcdex.integration.IntegrationManager.fireServerStarting(event);
    }

    @SubscribeEvent
    public void onServerStopping(ServerStoppingEvent event) {
        org.tp.tcdex.integration.IntegrationManager.fireServerStopping(event);
    }
}
