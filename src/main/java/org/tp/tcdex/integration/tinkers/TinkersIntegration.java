package org.tp.tcdex.integration.tinkers;

import net.minecraftforge.eventbus.api.IEventBus;
import org.tp.tcdex.api.spi.TcdexIntegration;

/**
 * Tinkers Construct 软联动 Add 模块外壳（自身零 {@code slimeknights.*} 直接引用，未装匠魂安全跳过）。
 */
public final class TinkersIntegration implements TcdexIntegration {

    public static final String MOD_ID = "tconstruct";

    @Override
    public String modId() {
        return MOD_ID;
    }

    @Override
    public String displayName() {
        return "Tinkers Construct";
    }

    @Override
    public void init(IEventBus modEventBus) {
        TinkersRuntime.init(modEventBus);
    }
}
