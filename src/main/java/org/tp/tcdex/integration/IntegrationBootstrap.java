package org.tp.tcdex.integration;

import org.tp.tcdex.api.spi.TcdexIntegrationRegistry;
import org.tp.tcdex.integration.curios.CuriosIntegration;
import org.tp.tcdex.integration.iceandfire.IceAndFireIntegration;
import org.tp.tcdex.integration.irons_spellbooks.IronSpellsIntegration;
import org.tp.tcdex.integration.tinkers.TinkersIntegration;

/**
 * 内置软联动 Add 模块统一注册引导器。
 */
public final class IntegrationBootstrap {

    private IntegrationBootstrap() {
    }

    public static void registerBuiltins() {
        TcdexIntegrationRegistry.register(new CuriosIntegration());
        TcdexIntegrationRegistry.register(new TinkersIntegration());
        TcdexIntegrationRegistry.register(new IceAndFireIntegration());
        TcdexIntegrationRegistry.register(new IronSpellsIntegration());
    }
}
