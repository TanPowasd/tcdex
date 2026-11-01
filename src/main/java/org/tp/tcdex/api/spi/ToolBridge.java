package org.tp.tcdex.api.spi;

import net.minecraft.util.RandomSource;
import net.minecraft.world.damagesource.DamageSource;
import net.minecraft.world.entity.EquipmentSlot;
import net.minecraft.world.entity.LivingEntity;
import net.minecraft.world.entity.player.Player;
import net.minecraft.world.item.ItemStack;
import org.tp.tcdex.api.chain.ChordDescriptor;
import org.tp.tcdex.api.chain.ElementActionType;
import org.tp.tcdex.api.element.Element;
import org.tp.tcdex.api.reaction.ElementReaction;

import javax.annotation.Nullable;
import java.util.ArrayList;
import java.util.List;
import java.util.Objects;

/**
 * 武器与词条系统软桥接 SPI（默认绑定 {@link #NOOP}，Tinkers 加载时替换为真实实现）。
 */
public interface ToolBridge {

    ToolBridge NOOP = new ToolBridge() {};

    final class Holder {
        private static volatile ToolBridge current = NOOP;
    }

    static ToolBridge get() {
        return Holder.current;
    }

    static boolean isActive() {
        return Holder.current != NOOP;
    }

    static void install(ToolBridge bridge) {
        Holder.current = Objects.requireNonNull(bridge, "bridge");
    }

    // ===== 工具基础判定 =====
    default boolean isModifiableTool(ItemStack stack) { return false; }
    default boolean isInitializedTool(ItemStack stack) { return false; }
    default boolean isUsableTool(ItemStack stack) { return false; }
    default boolean hasModifier(ItemStack stack, String modifierId) { return false; }

    /** 玩家已穿戴/手持的全部可用可强化工具（护甲 4 槽 + 主副手） */
    default List<ItemStack> allEquippedUsable(Player player) {
        if (!isActive() || player == null) {
            return List.of();
        }
        List<ItemStack> list = new ArrayList<>(6);
        for (EquipmentSlot slot : EquipmentSlot.values()) {
            ItemStack s = player.getItemBySlot(slot);
            if (isUsableTool(s)) {
                list.add(s);
            }
        }
        return list;
    }

    @Nullable
    default ItemStack firstHeldUsable(Player player) {
        if (!isActive() || player == null) {
            return null;
        }
        ItemStack main = player.getMainHandItem();
        if (isUsableTool(main)) {
            return main;
        }
        ItemStack off = player.getOffhandItem();
        return isUsableTool(off) ? off : null;
    }

    /** 玩家主副手当前握持的可用可强化工具（1~2 把） */
    default List<ItemStack> heldUsableTools(Player player) {
        if (!isActive() || player == null) {
            return List.of();
        }
        List<ItemStack> list = new ArrayList<>(2);
        ItemStack main = player.getMainHandItem();
        if (isUsableTool(main)) {
            list.add(main);
        }
        ItemStack off = player.getOffhandItem();
        if (isUsableTool(off)) {
            list.add(off);
        }
        return list;
    }

    // ===== 武器元素与催化 =====
    @Nullable
    default Element getWeaponElement(ItemStack stack) { return null; }
    @Nullable
    default Element getOrInitWeaponElement(ItemStack stack, RandomSource random) { return null; }
    default void setWeaponElement(ItemStack stack, Element element) {}
    default void applyFiveForcesHitState(ItemStack stack, Player player, LivingEntity target, Element element) {}
    default int getCatalystLevel(ItemStack stack) { return 0; }
    default void addCatalystProgress(ItemStack stack, int amount) {}

    // ===== 光等与精通 =====
    default float getToolLightLevel(ItemStack stack) { return 0f; }
    default int getToolBaseLight(ItemStack stack) { return 0; }
    default int getToolInfusion(ItemStack stack) { return 0; }
    default void setToolLightOverride(ItemStack stack, int value) {}
    default void addToolInfusion(ItemStack stack, int amount) {}
    default boolean hasToolLightOverride(ItemStack stack) { return false; }
    default void clearToolLightOverride(ItemStack stack) {}
    default int getToolElementalMastery(ItemStack stack) { return 0; }

    // ===== HUD 专属词条状态查询（万般皆允 / 急切刀锋） =====
    default byte getApModeCode(ItemStack stack) { return 0; }
    default float getApForbidden(ItemStack stack) { return 0f; }
    default int getApSinTicks(ItemStack stack) { return 0; }
    default int getApCombo(ItemStack stack) { return 0; }
    default int getEagerBuffTicks(Player player) { return 0; }
    default int getEagerCooldownTicks(Player player) { return 0; }

    // ===== 玩家护盾与怪物护盾 Hook =====
    default float modifyAbsorbed(Player player, float damageAmount, float absorbed) { return absorbed; }
    default float modifyRegenRate(Player player, float rate) { return rate; }
    default float modifyBreakOverflow(Player player, DamageSource source, float overflow) { return overflow; }
    default void onPlayerShieldBreak(Player player, DamageSource source, float overflow) {}

    default float modifyElementalDamage(ItemStack stack, Element element, float amount) { return amount; }
    default float modifyShieldEfficiency(ItemStack stack, Element shieldElement, float efficiency) { return efficiency; }
    default float modifyKineticDamage(ItemStack stack, LivingEntity target, float amount) { return amount; }
    default float modifyKineticShieldEfficiency(ItemStack stack, Element shieldElement, float efficiency) { return efficiency; }
    default float modifyBreakExplosion(ItemStack stack, LivingEntity target, Element shieldElement, float damage) { return damage; }
    default void onShieldBreak(ItemStack stack, LivingEntity target, Element shieldElement, LivingEntity attacker) {}

    // ===== 关键词 / 反应 / 交响连携 Hook =====
    default float modifyKeywordMultiplier(ItemStack stack, Element keyword, float multiplier) { return multiplier; }
    default float modifyKeywordDamage(ItemStack stack, Element keyword, float damage) { return damage; }
    default float modifyKeywordRadius(ItemStack stack, Element keyword, float radius) { return radius; }

    default float modifyReactionAuraCost(ItemStack stack, ElementReaction reaction, float auraCost) { return auraCost; }
    default float modifyReactionDuration(ItemStack stack, ElementReaction reaction, float duration) { return duration; }
    default float modifyReactionRadius(ItemStack stack, ElementReaction reaction, float radius) { return radius; }
    default float modifyReactionIntensity(ItemStack stack, ElementReaction reaction, float intensity) { return intensity; }
    default float modifyReactionDamage(ItemStack stack, ElementReaction reaction, float damage) { return damage; }
    default int modifyReactionCooldown(ItemStack stack, ElementReaction reaction, int cooldown) { return cooldown; }
    default void onReactionTriggered(ItemStack stack, LivingEntity target, ElementReaction reaction,
                                     @Nullable LivingEntity source, float intensity) {}

    default float modifyConcertoGain(ItemStack stack, Element element, ElementActionType actionType, float concerto) { return concerto; }
    default float modifyChordDamage(ItemStack stack, ChordDescriptor chord, float damage) { return damage; }
    default float modifyChordRadius(ItemStack stack, ChordDescriptor chord, float radius) { return radius; }
    default int modifyChordCooldown(ItemStack stack, int cooldown) { return cooldown; }
    default int modifyFinaleBuffDuration(ItemStack stack, int duration) { return duration; }
    default float modifyFinisherDamage(ItemStack stack, float damage) { return damage; }
    default float modifyFinisherRadius(ItemStack stack, float radius) { return radius; }
    default void onChordRelease(ItemStack stack, LivingEntity player, ChordDescriptor chord, @Nullable LivingEntity center) {}
    default void onChainFinisher(ItemStack stack, LivingEntity player, LivingEntity target, ChordDescriptor chord) {}

    /** 击杀目标时统一派发（替代独立 LivingDeathEvent 订阅） */
    default void onLivingDeath(net.minecraftforge.event.entity.living.LivingDeathEvent event,
                               LivingEntity attacker, LivingEntity target) {}
}
