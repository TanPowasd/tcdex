package org.tp.tcdex;

import com.mojang.logging.LogUtils;
import net.minecraft.world.entity.Entity;
import net.minecraft.world.level.Level;
import net.minecraftforge.api.distmarker.Dist;
import net.minecraftforge.common.MinecraftForge;
import net.minecraftforge.event.server.ServerStartingEvent;
import net.minecraftforge.event.server.ServerStoppingEvent;
import net.minecraftforge.eventbus.api.IEventBus;
import net.minecraftforge.fml.DistExecutor;
import net.minecraftforge.fml.common.Mod;
import net.minecraftforge.fml.config.ModConfig;
import net.minecraftforge.fml.event.lifecycle.FMLCommonSetupEvent;
import net.minecraftforge.fml.javafmlmod.FMLJavaModLoadingContext;
import org.slf4j.Logger;
import org.tp.tcdex.api.spi.TcdexIntegration;
import org.tp.tcdex.api.spi.TcdexIntegrationRegistry;
import org.tp.tcdex.client.TcdexClient;
import org.tp.tcdex.combat.CombatPipelineOrchestrator;
import org.tp.tcdex.command.TcdexCommands;
import org.tp.tcdex.core.TcdexConstants;
import org.tp.tcdex.core.config.TcdexConfig;
import org.tp.tcdex.core.registry.TcdexCreativeTabs;
import org.tp.tcdex.core.registry.TcdexEffects;
import org.tp.tcdex.core.registry.TcdexItems;
import org.tp.tcdex.datagen.ModDataGen;
import org.tp.tcdex.gametest.TcdexGameTests;
import org.tp.tcdex.integration.IntegrationBootstrap;
import org.tp.tcdex.network.TcdexNetwork;
import org.tp.tcdex.state.player.PlayerCombatCapability;
import org.tp.tcdex.state.world.LevelCombatCapability;

import java.util.List;
import java.util.concurrent.CopyOnWriteArrayList;

/**
 * TCDEX（原命）v2 模组主入口。
 */
@Mod(Tcdex.MODID)
public final class Tcdex {

    public static final String MODID = TcdexConstants.MODID;
    private static final Logger LOGGER = LogUtils.getLogger();
    private static final List<Runnable> COMMON_SETUP_HOOKS = new CopyOnWriteArrayList<>();

    public Tcdex(FMLJavaModLoadingContext context) {
        IEventBus modEventBus = context.getModEventBus();

        // 1. 网络协议通道
        TcdexNetwork.register();

        // 2. 核心注册表（药水效果、物品、创造栏）与配置/数据生成监听
        TcdexEffects.register(modEventBus);
        TcdexItems.register(modEventBus);
        TcdexCreativeTabs.register(modEventBus);
        modEventBus.addListener(TcdexConfig::onConfigEvent);
        modEventBus.addListener(ModDataGen::gatherData);
        modEventBus.addListener(TcdexGameTests::register);

        // 3. 统一玩家与世界 Capability
        modEventBus.addListener(PlayerCombatCapability::onRegisterCapabilities);
        modEventBus.addListener(LevelCombatCapability::onRegisterCapabilities);
        modEventBus.addListener(this::onCommonSetup);

        IEventBus forgeBus = MinecraftForge.EVENT_BUS;
        forgeBus.addGenericListener(Entity.class, PlayerCombatCapability::onAttachEntityCapabilities);
        forgeBus.addGenericListener(Level.class, LevelCombatCapability::onAttachLevelCapabilities);
        forgeBus.addListener(PlayerCombatCapability::onPlayerClone);
        forgeBus.addListener(PlayerCombatCapability::onPlayerChangedDimension);
        forgeBus.addListener(TcdexCommands::onRegisterCommands);
        forgeBus.addListener(this::onServerStarting);
        forgeBus.addListener(this::onServerStopping);

        // 4. 唯一核心战斗与 Tick 编排管线
        CombatPipelineOrchestrator.init(forgeBus);

        // 5. 内置软联动 Add 包注册与按需挂载
        IntegrationBootstrap.registerBuiltins();
        TcdexIntegrationRegistry.setLateInitHandler(integration -> tryInitIntegration(integration, modEventBus));
        for (TcdexIntegration integration : TcdexIntegrationRegistry.registered()) {
            tryInitIntegration(integration, modEventBus);
        }

        // 6. 纯客户端层隔离初始化
        DistExecutor.unsafeRunWhenOn(Dist.CLIENT, () -> () -> TcdexClient.init(modEventBus, forgeBus));

        // 7. 配置文件 config/tcdex-common.toml
        context.registerConfig(ModConfig.Type.COMMON, TcdexConfig.SPEC);
    }

    public static void addCommonSetupHook(Runnable hook) {
        if (hook != null) {
            COMMON_SETUP_HOOKS.add(hook);
        }
    }

    private static void tryInitIntegration(TcdexIntegration integration, IEventBus modEventBus) {
        try {
            if (integration.shouldLoad()) {
                integration.init(modEventBus);
                TcdexIntegrationRegistry.markActive(integration);
                LOGGER.info("TCDEX 已启用软联动 Add 包: {} ({})", integration.displayName(), integration.modId());
            }
        } catch (Throwable t) {
            LOGGER.error("初始化软联动 Add 包失败: {}", integration.modId(), t);
        }
    }

    private void onCommonSetup(final FMLCommonSetupEvent event) {
        for (Runnable hook : COMMON_SETUP_HOOKS) {
            try {
                hook.run();
            } catch (Throwable t) {
                LOGGER.error("TCDEX commonSetup 钩子执行异常", t);
            }
        }
        for (TcdexIntegration integration : TcdexIntegrationRegistry.active()) {
            try {
                integration.onCommonSetup(event);
            } catch (Throwable t) {
                LOGGER.error("联动 Add 包 commonSetup 失败: {}", integration.modId(), t);
            }
        }
        LOGGER.info("TCDEX v2 commonSetup 完成，活跃软联动 Add 包 {} 个",
                TcdexIntegrationRegistry.active().size());
    }

    private void onServerStarting(final ServerStartingEvent event) {
        for (TcdexIntegration integration : TcdexIntegrationRegistry.active()) {
            try {
                integration.onServerStarting(event);
            } catch (Throwable t) {
                LOGGER.error("联动 Add 包 serverStarting 失败: {}", integration.modId(), t);
            }
        }
    }

    private void onServerStopping(final ServerStoppingEvent event) {
        for (TcdexIntegration integration : TcdexIntegrationRegistry.active()) {
            try {
                integration.onServerStopping(event);
            } catch (Throwable t) {
                LOGGER.error("联动 Add 包 serverStopping 失败: {}", integration.modId(), t);
            }
        }
    }
}
