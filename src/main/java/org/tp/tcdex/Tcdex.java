package org.tp.tcdex;

import com.mojang.logging.LogUtils;
import net.minecraftforge.api.distmarker.Dist;
import net.minecraftforge.common.MinecraftForge;
import net.minecraftforge.event.server.ServerStartingEvent;
import net.minecraftforge.event.server.ServerStoppingEvent;
import net.minecraftforge.eventbus.api.IEventBus;
import net.minecraftforge.eventbus.api.SubscribeEvent;
import net.minecraftforge.fml.DistExecutor;
import net.minecraftforge.fml.ModLoadingContext;
import net.minecraftforge.fml.common.Mod;
import net.minecraftforge.fml.config.ModConfig;
import net.minecraftforge.fml.event.lifecycle.FMLCommonSetupEvent;
import net.minecraftforge.fml.javafmlmod.FMLJavaModLoadingContext;
import org.slf4j.Logger;
import org.tp.tcdex.api.TcdexIntegrationRegistry;
import org.tp.tcdex.chain.ChainJsonLoader;
import org.tp.tcdex.effect.TcdexEffects;
import org.tp.tcdex.element.CustomElementJsonLoader;
import org.tp.tcdex.integration.IntegrationManager;
import org.tp.tcdex.mastery.MasteryJsonLoader;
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

        // 网络通道（状态同步 / 按键请求）
        PacketHandler.register();

        // 客户端按键：全部集中在 TcdexKeybinds，经 DistExecutor 保证客户端类不在服务端加载
        DistExecutor.unsafeRunWhenOn(Dist.CLIENT,
                () -> () -> org.tp.tcdex.client.TcdexKeybinds.register(modEventBus));

        // 所有外部 mod 联动 Add 包（Tinkers / 冰火 / 铁魔法 / JEI 等）
        IntegrationManager.init(modEventBus);

        // 自定义药水效果（吞噬 / 战争旗帜 / 增幅）
        TcdexEffects.register(modEventBus);

        // commonSetup、物品与创造模式页签
        modEventBus.addListener(this::commonSetup);
        ModItems.registerItems(modEventBus);
        ModCreativeModeTabs.registerCreativeModeTabs(modEventBus);

        // 服务端生命周期事件
        MinecraftForge.EVENT_BUS.register(this);

        // config/tcdex-common.toml
        ModLoadingContext.get().registerConfig(ModConfig.Type.COMMON, Config.SPEC);
    }

    private void commonSetup(final FMLCommonSetupEvent event) {
        // 先加载自定义元素，再加载链/精通——链 JSON 的 contains/exclude 可能引用
        // 自定义元素 id，加载顺序颠倒会让这些元素解析失败被静默丢弃（审计 #18）。
        CustomElementJsonLoader.loadAll();
        // config/tcdex-chain/*.json 简易元素链
        ChainJsonLoader.loadAll();
        // config/tcdex-mastery/*.json 自定义精通树
        MasteryJsonLoader.loadAll();

        IntegrationManager.fireCommonSetup(event);

        LOGGER.info("TCDEX common setup 完成：JSON 扩展（元素/连携/精通树）已加载，活跃联动 Add 包 {} 个",
                TcdexIntegrationRegistry.getActive().size());
    }

    @SubscribeEvent
    public void onServerStarting(ServerStartingEvent event) {
        IntegrationManager.fireServerStarting(event);
    }

    @SubscribeEvent
    public void onServerStopping(ServerStoppingEvent event) {
        IntegrationManager.fireServerStopping(event);
    }
}
