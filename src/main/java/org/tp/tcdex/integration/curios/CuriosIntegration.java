package org.tp.tcdex.integration.curios;

import net.minecraftforge.eventbus.api.IEventBus;
import net.minecraftforge.fml.event.lifecycle.FMLCommonSetupEvent;
import org.tp.tcdex.api.spi.TcdexIntegration;

/**
 * Curios 软依赖联动入口（当 Curios 未安装时不触发任何 {@code top.theillusivec4.curios.*} 类加载）。
 */
public final class CuriosIntegration implements TcdexIntegration {

    public static final String MOD_ID = "curios";

    @Override
    public String modId() {
        return MOD_ID;
    }

    @Override
    public String displayName() {
        return "Curios API (Artifacts)";
    }

    @Override
    public void init(IEventBus modEventBus) {
        CuriosArtifactSupport.installSlotBridge();
    }

    @Override
    public void onCommonSetup(FMLCommonSetupEvent event) {
        event.enqueueWork(CuriosArtifactSupport::registerArtifactCurios);
    }
}
