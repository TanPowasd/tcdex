package org.tp.tcdex.domain.light;

import net.minecraft.world.entity.EquipmentSlot;
import net.minecraft.world.entity.ai.attributes.Attributes;
import net.minecraft.world.entity.player.Player;
import net.minecraft.world.item.AxeItem;
import net.minecraft.world.item.BowItem;
import net.minecraft.world.item.CrossbowItem;
import net.minecraft.world.item.Item;
import net.minecraft.world.item.ItemStack;
import net.minecraft.world.item.SwordItem;
import net.minecraft.world.item.TridentItem;
import net.minecraft.world.level.Level;
import org.tp.tcdex.api.spi.ToolBridge;
import org.tp.tcdex.core.config.ConfigSnapshot;
import org.tp.tcdex.domain.artifact.ArtifactBonusService;

import java.util.List;
import java.util.concurrent.CopyOnWriteArrayList;

/**
 * 物品、武器、盔甲与玩家综合光等计算服务。
 */
public final class EquipmentLightEvaluator {

    public interface ItemLightProvider {
        boolean canProvide(ItemStack stack);
        int getLightLevel(ItemStack stack);
        default void setLightLevel(ItemStack stack, int value) {}
    }

    private static final List<ItemLightProvider> ITEM_PROVIDERS = new CopyOnWriteArrayList<>();

    private EquipmentLightEvaluator() {
    }

    public static void registerItemLightProvider(ItemLightProvider provider) {
        if (provider != null && !ITEM_PROVIDERS.contains(provider)) {
            ITEM_PROVIDERS.add(provider);
        }
    }

    public static boolean isModifiableTool(ItemStack stack) {
        return ToolBridge.isActive() && ToolBridge.get().isModifiableTool(stack);
    }

    public static boolean isInitializedToolOrArmor(ItemStack stack) {
        return ToolBridge.isActive() && ToolBridge.get().isInitializedTool(stack);
    }

    public static boolean isNonTinkerWeapon(ItemStack stack) {
        if (stack.isEmpty() || isModifiableTool(stack)) {
            return false;
        }
        Item item = stack.getItem();
        if (item instanceof SwordItem || item instanceof AxeItem
                || item instanceof BowItem || item instanceof CrossbowItem
                || item instanceof TridentItem) {
            return true;
        }
        return stack.getAttributeModifiers(EquipmentSlot.MAINHAND)
                .containsKey(Attributes.ATTACK_DAMAGE);
    }

    public static int getBaseLightLevel(ItemStack stack) {
        return isInitializedToolOrArmor(stack) ? ToolBridge.get().getToolBaseLight(stack) : 0;
    }

    public static int getInfusionLevel(ItemStack stack) {
        return isInitializedToolOrArmor(stack) ? ToolBridge.get().getToolInfusion(stack) : 0;
    }

    public static int getItemLightLevel(ItemStack stack) {
        if (stack == null || stack.isEmpty()) {
            return 0;
        }
        if (isInitializedToolOrArmor(stack)) {
            return (int) ToolBridge.get().getToolLightLevel(stack);
        }
        for (ItemLightProvider provider : ITEM_PROVIDERS) {
            if (provider.canProvide(stack)) {
                return provider.getLightLevel(stack);
            }
        }
        if (isNonTinkerWeapon(stack)) {
            return ConfigSnapshot.get().light().nonTinkersWeaponLight();
        }
        return 0;
    }

    public static void setItemLightLevel(ItemStack stack, int value) {
        if (isInitializedToolOrArmor(stack)) {
            ToolBridge.get().setToolLightOverride(stack, value);
            return;
        }
        for (ItemLightProvider provider : ITEM_PROVIDERS) {
            if (provider.canProvide(stack)) {
                provider.setLightLevel(stack, value);
                return;
            }
        }
    }

    public static boolean hasLightLevelOverride(ItemStack stack) {
        return isInitializedToolOrArmor(stack) && ToolBridge.get().hasToolLightOverride(stack);
    }

    public static void clearLightLevelOverride(ItemStack stack) {
        if (isInitializedToolOrArmor(stack)) {
            ToolBridge.get().clearToolLightOverride(stack);
        }
    }

    public static void addInfusionLevel(ItemStack stack, int amount) {
        if (isInitializedToolOrArmor(stack)) {
            ToolBridge.get().addToolInfusion(stack, amount);
        }
    }

    public static int getPlayerAverageLightLevel(Player player) {
        int total = 0;
        int count = 0;
        for (ItemStack armor : player.getArmorSlots()) {
            int light = getItemLightLevel(armor);
            if (light > 0) {
                total += light;
                count++;
            }
        }
        int mainLight = getItemLightLevel(player.getMainHandItem());
        if (mainLight > 0) {
            total += mainLight;
            count++;
        }
        int offLight = getItemLightLevel(player.getOffhandItem());
        if (offLight > 0) {
            total += offLight;
            count++;
        }
        int artifactLight = ArtifactBonusService.getTotalLight(player);
        if (count == 0) {
            return artifactLight;
        }
        return (int) Math.round((double) (total + artifactLight) / count);
    }

    public static int getPlayerArmorLightLevel(Player player) {
        int total = 0;
        int count = 0;
        for (ItemStack armor : player.getArmorSlots()) {
            int light = getItemLightLevel(armor);
            if (light > 0) {
                total += light;
                count++;
            }
        }
        int base = count == 0 ? 0 : (int) Math.round((double) total / count);
        return base + ArtifactBonusService.getTotalLight(player);
    }

    public static int getPlayerWeaponLightLevel(Player player) {
        return getItemLightLevel(player.getMainHandItem());
    }

    public static int getPlayerAttackLightLevel(Player player) {
        int total = 0;
        int count = 0;
        for (ItemStack armor : player.getArmorSlots()) {
            total += getItemLightLevel(armor);
            count++;
        }
        total += getItemLightLevel(player.getMainHandItem());
        count++;
        int base = count == 0 ? 0 : (int) Math.round((double) total / count);
        return base + ArtifactBonusService.getTotalLight(player);
    }

    public static int getAllPlayersArmorAverage(Level level) {
        if (level.isClientSide || level.getServer() == null) {
            return 0;
        }
        var players = level.getServer().getPlayerList().getPlayers();
        if (players.isEmpty()) {
            return 0;
        }
        int total = 0;
        for (Player player : players) {
            total += getPlayerArmorLightLevel(player);
        }
        return (int) Math.round((double) total / players.size());
    }
}
