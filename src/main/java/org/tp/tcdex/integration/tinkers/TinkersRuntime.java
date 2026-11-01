package org.tp.tcdex.integration.tinkers;

import net.minecraftforge.eventbus.api.IEventBus;
import org.tp.tcdex.api.spi.ToolBridge;
import org.tp.tcdex.integration.tinkers.modifier.ModifierExclusivity;
import org.tp.tcdex.integration.tinkers.modifier.elemental.ElementalModifier;
import org.tp.tcdex.integration.tinkers.modifier.elemental.FiveForcesModifier;
import org.tp.tcdex.integration.tinkers.modifier.elemental.PrismResonanceModifier;
import org.tp.tcdex.integration.tinkers.modifier.hook.TcdexHooks;
import org.tp.tcdex.integration.tinkers.modifier.melee.ArcAmplifierModifier;
import org.tp.tcdex.integration.tinkers.modifier.melee.BurningFistsModifier;
import org.tp.tcdex.integration.tinkers.modifier.melee.BurstBarrierModifier;
import org.tp.tcdex.integration.tinkers.modifier.melee.CombatEchoModifier;
import org.tp.tcdex.integration.tinkers.modifier.melee.EagerEdgeModifier;
import org.tp.tcdex.integration.tinkers.modifier.melee.KineticSiphonModifier;
import org.tp.tcdex.integration.tinkers.modifier.melee.KineticTremorsModifier;
import org.tp.tcdex.integration.tinkers.modifier.melee.SynthoModifier;
import org.tp.tcdex.integration.tinkers.modifier.special.AllPermittedModifier;
import org.tp.tcdex.integration.tinkers.modifier.special.ElementalMasteryModifier;
import org.tp.tcdex.integration.tinkers.modifier.special.WarBannerModifier;

/**
 * 匠魂类隔离加载器：仅当 {@code tconstruct} 确实安装时才由 {@link TinkersIntegration} 触发类加载。
 */
final class TinkersRuntime {

    private TinkersRuntime() {
    }

    static void init(IEventBus modEventBus) {
        // 确保全部 10 个自定义 ModuleHook 完成注册
        TcdexHooks.init();

        // 注入软桥接实现
        ToolBridge.install(new TinkersToolBridge());

        // 注册双向词条互斥表
        ModifierExclusivity.registerAll();

        // 注册全部 14 个匠魂词条
        modEventBus.addListener(EagerEdgeModifier::registerModifier);
        modEventBus.addListener(AllPermittedModifier::registerModifier);
        modEventBus.addListener(CombatEchoModifier::registerModifier);
        modEventBus.addListener(ElementalModifier::registerModifier);
        modEventBus.addListener(PrismResonanceModifier::registerModifier);
        modEventBus.addListener(FiveForcesModifier::registerModifier);
        modEventBus.addListener(SynthoModifier::registerModifier);
        modEventBus.addListener(BurningFistsModifier::registerModifier);
        modEventBus.addListener(ArcAmplifierModifier::registerModifier);
        modEventBus.addListener(BurstBarrierModifier::registerModifier);
        modEventBus.addListener(KineticTremorsModifier::registerModifier);
        modEventBus.addListener(KineticSiphonModifier::registerModifier);
        modEventBus.addListener(WarBannerModifier::registerModifier);
        modEventBus.addListener(ElementalMasteryModifier::registerModifier);
    }
}
