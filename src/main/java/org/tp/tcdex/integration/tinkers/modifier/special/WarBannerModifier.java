package org.tp.tcdex.integration.tinkers.modifier.special;

import net.minecraft.network.chat.Component;
import org.tp.tcdex.core.TcdexConstants;
import org.tp.tcdex.integration.tinkers.modifier.base.TcdexBaseModifier;
import slimeknights.tconstruct.library.modifiers.ModifierId;
import slimeknights.tconstruct.library.modifiers.ModifierManager;

/**
 * 战争旗帜 (war_banner)：击杀扬旗（最多 4 层，8 秒），8 格内玩家伤害 +8%/层、每秒治疗 0.5/层。
 *
 * <p>实际击杀扬旗、增伤与治疗由唯一战斗管线 {@code CombatPipelineOrchestrator} 通过
 * {@code ToolBridge.hasModifier(tool, "war_banner")} 确定性编排。</p>
 */
public class WarBannerModifier extends TcdexBaseModifier {

    public static void registerModifier(ModifierManager.ModifierRegistrationEvent event) {
        event.registerStatic(new ModifierId(TcdexConstants.MODID, "war_banner"), new WarBannerModifier());
    }

    @Override
    public Component getDisplayName(int level) {
        return super.getDisplayName();
    }
}
