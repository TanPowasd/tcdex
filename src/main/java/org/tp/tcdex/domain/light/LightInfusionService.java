package org.tp.tcdex.domain.light;

import net.minecraft.world.entity.player.Player;
import net.minecraft.world.item.ItemStack;
import org.tp.tcdex.core.registry.TcdexItems;

/**
 * 光之精华灌注服务：主副手分别握持精华与可升级工具/护甲时消耗 1 个光之精华提升 1 光等。
 */
public final class LightInfusionService {

    private LightInfusionService() {
    }

    /**
     * @return 是否成功执行灌注（调用方应取消右键事件）
     */
    public static boolean tryInfuseWithEssence(Player player) {
        if (player == null || player.level().isClientSide) {
            return false;
        }
        ItemStack mainHand = player.getMainHandItem();
        ItemStack offHand = player.getOffhandItem();
        boolean mainIsEssence = mainHand.is(TcdexItems.LIGHT_ESSENCE.get());
        boolean offIsEssence = offHand.is(TcdexItems.LIGHT_ESSENCE.get());

        if (mainIsEssence && EquipmentLightEvaluator.isInitializedToolOrArmor(offHand)) {
            EquipmentLightEvaluator.addInfusionLevel(offHand, 1);
            mainHand.shrink(1);
            return true;
        }
        if (offIsEssence && EquipmentLightEvaluator.isInitializedToolOrArmor(mainHand)) {
            EquipmentLightEvaluator.addInfusionLevel(mainHand, 1);
            offHand.shrink(1);
            return true;
        }
        return false;
    }
}
