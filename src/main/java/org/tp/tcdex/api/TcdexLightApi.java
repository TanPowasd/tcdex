package org.tp.tcdex.api;

import net.minecraft.core.BlockPos;
import net.minecraft.world.entity.LivingEntity;
import net.minecraft.world.entity.player.Player;
import net.minecraft.world.item.ItemStack;
import net.minecraft.world.level.Level;
import org.tp.tcdex.domain.light.EquipmentLightEvaluator;
import org.tp.tcdex.domain.light.LightDamageCurve;
import org.tp.tcdex.domain.light.LightInfusionService;
import org.tp.tcdex.domain.light.WorldLightField;

/**
 * TCDEX 光等系统（物品、实体、世界场、注光与光等压制曲线）对外 API 门面。
 */
public final class TcdexLightApi {

    private TcdexLightApi() {
    }

    // ===== 物品与玩家装备光等 =====

    public static int getItemLightLevel(ItemStack stack) {
        return EquipmentLightEvaluator.getItemLightLevel(stack);
    }

    public static void setItemLightLevel(ItemStack stack, int value) {
        EquipmentLightEvaluator.setItemLightLevel(stack, value);
    }

    public static int getPlayerArmorLightLevel(Player player) {
        return EquipmentLightEvaluator.getPlayerArmorLightLevel(player);
    }

    public static int getPlayerWeaponLightLevel(Player player) {
        return EquipmentLightEvaluator.getPlayerWeaponLightLevel(player);
    }

    public static int getPlayerAttackLightLevel(Player player) {
        return EquipmentLightEvaluator.getPlayerAttackLightLevel(player);
    }

    public static int getPlayerAverageLightLevel(Player player) {
        return EquipmentLightEvaluator.getPlayerAverageLightLevel(player);
    }

    public static boolean tryInfuseWithEssence(Player player) {
        return LightInfusionService.tryInfuseWithEssence(player);
    }

    public static void addInfusionLevel(ItemStack stack, int amount) {
        EquipmentLightEvaluator.addInfusionLevel(stack, amount);
    }

    // ===== 世界场与实体光等 =====

    public static int getBaseWorldLight(Level level, BlockPos pos) {
        return WorldLightField.getBaseWorldLight(level, pos);
    }

    public static int getEntityLightLevel(LivingEntity entity) {
        return WorldLightField.getMonsterLightLevel(entity);
    }

    public static void setEntityLightLevel(LivingEntity entity, int value) {
        WorldLightField.setMonsterLightLevel(entity, value);
    }

    // ===== 光等压制曲线与扩展提供器 =====

    public static float getDealtMultiplier(int attackerLight, int defenderLight) {
        return LightDamageCurve.getDealtMultiplier(attackerLight, defenderLight);
    }

    public static float getTakenMultiplier(int attackerLight, int defenderLight) {
        return LightDamageCurve.getTakenMultiplier(attackerLight, defenderLight);
    }

    public static void registerItemLightProvider(EquipmentLightEvaluator.ItemLightProvider provider) {
        EquipmentLightEvaluator.registerItemLightProvider(provider);
    }

    public static void registerEntityLightProvider(WorldLightField.EntityLightProvider provider) {
        WorldLightField.registerEntityLightProvider(provider);
    }

    public static void registerDamageModifierProvider(LightDamageCurve.DamageModifierProvider provider) {
        LightDamageCurve.registerDamageModifierProvider(provider);
    }
}
