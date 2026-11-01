package org.tp.tcdex.integration.tinkers;

import net.minecraft.resources.ResourceLocation;
import net.minecraft.util.RandomSource;
import net.minecraft.world.InteractionHand;
import net.minecraft.world.damagesource.DamageSource;
import net.minecraft.world.entity.EquipmentSlot;
import net.minecraft.world.entity.LivingEntity;
import net.minecraft.world.entity.player.Player;
import net.minecraft.world.item.ItemStack;
import net.minecraftforge.event.entity.living.LivingDeathEvent;
import org.tp.tcdex.api.chain.ChordDescriptor;
import org.tp.tcdex.api.chain.ElementActionType;
import org.tp.tcdex.api.element.Element;
import org.tp.tcdex.api.element.Elements;
import org.tp.tcdex.api.reaction.ElementReaction;
import org.tp.tcdex.api.spi.ToolBridge;
import org.tp.tcdex.core.TcdexConstants;
import org.tp.tcdex.integration.tinkers.catalyst.CatalystManager;
import org.tp.tcdex.integration.tinkers.modifier.ModifierHelper;
import org.tp.tcdex.integration.tinkers.modifier.elemental.ElementalModifier;
import org.tp.tcdex.integration.tinkers.modifier.elemental.FiveForcesModifier;
import org.tp.tcdex.integration.tinkers.modifier.elemental.PrismResonanceModifier;
import org.tp.tcdex.integration.tinkers.modifier.hook.TcdexHooks;
import org.tp.tcdex.integration.tinkers.modifier.special.AllPermittedModifier;
import org.tp.tcdex.integration.tinkers.modifier.special.ElementalMasteryModifier;
import org.tp.tcdex.state.player.PlayerCombatCapability;
import org.tp.tcdex.state.player.PlayerCombatProfile;
import slimeknights.tconstruct.library.materials.definition.IMaterial;
import slimeknights.tconstruct.library.materials.definition.MaterialVariant;
import slimeknights.tconstruct.library.modifiers.Modifier;
import slimeknights.tconstruct.library.modifiers.ModifierEntry;
import slimeknights.tconstruct.library.tools.item.IModifiable;
import slimeknights.tconstruct.library.tools.nbt.ToolStack;

import javax.annotation.Nullable;
import java.util.ArrayList;
import java.util.HashSet;
import java.util.List;
import java.util.Set;

/**
 * 匠魂 3 软桥接 SPI 实现（仅在 {@code tconstruct} 已加载时挂载到 {@link ToolBridge}）。
 */
public final class TinkersToolBridge implements ToolBridge {

    private static final ResourceLocation LIGHT_LEVEL_KEY = TcdexConstants.id("light_level");
    private static final ResourceLocation LIGHT_LEVEL_OVERRIDE_KEY = TcdexConstants.id("light_level_override");

    @Override
    public boolean isModifiableTool(ItemStack stack) {
        return !stack.isEmpty() && stack.getItem() instanceof IModifiable;
    }

    @Override
    public boolean isInitializedTool(ItemStack stack) {
        return isModifiableTool(stack) && ToolStack.isInitialized(stack);
    }

    @Override
    public boolean isUsableTool(ItemStack stack) {
        return isInitializedTool(stack) && !ToolStack.from(stack).isBroken();
    }

    @Override
    public boolean hasModifier(ItemStack stack, String modifierId) {
        if (!isModifiableTool(stack) || modifierId == null || modifierId.isEmpty()) {
            return false;
        }
        ToolStack tool = ToolStack.from(stack);
        for (ModifierEntry entry : tool.getModifierList()) {
            if (entry.getId().getPath().equals(modifierId) || entry.getId().toString().equals(modifierId)) {
                return true;
            }
        }
        return false;
    }

    @Override
    @Nullable
    public Element getWeaponElement(ItemStack stack) {
        ToolStack tool = toolFrom(stack);
        if (tool == null) {
            return null;
        }
        for (ModifierEntry entry : tool.getModifierList()) {
            if (entry.getModifier() instanceof PrismResonanceModifier) {
                return Elements.PRISM;
            }
        }
        return ElementalModifier.parseElement(tool.getPersistentData().getString(ElementalModifier.ELEMENT_KEY));
    }

    @Override
    @Nullable
    public Element getOrInitWeaponElement(ItemStack stack, RandomSource random) {
        ToolStack tool = toolFrom(stack);
        if (tool == null) {
            return null;
        }
        for (ModifierEntry entry : tool.getModifierList()) {
            if (entry.getModifier() instanceof PrismResonanceModifier) {
                return Elements.PRISM;
            }
        }
        for (ModifierEntry entry : tool.getModifierList()) {
            if (entry.getModifier() instanceof ElementalModifier elemental) {
                Element element = elemental.getElement(tool, random);
                tool.updateStack(stack);
                return element;
            }
        }
        return null;
    }

    @Override
    public void setWeaponElement(ItemStack stack, Element element) {
        if (!isInitializedTool(stack) || element == null) {
            return;
        }
        ToolStack tool = ToolStack.from(stack);
        tool.getPersistentData().putString(ElementalModifier.ELEMENT_KEY, element.id());
        tool.updateStack(stack);
    }

    @Override
    public void applyFiveForcesHitState(ItemStack stack, Player player, LivingEntity target, Element element) {
        ToolStack tool = toolFrom(stack);
        if (tool != null) {
            FiveForcesModifier.applyHitState(tool, player, target, element);
        }
    }

    @Override
    public int getCatalystLevel(ItemStack stack) {
        return isModifiableTool(stack) ? CatalystManager.getLevel(ToolStack.from(stack)) : 0;
    }

    @Override
    public void addCatalystProgress(ItemStack stack, int amount) {
        if (!isModifiableTool(stack)) {
            return;
        }
        ToolStack tool = ToolStack.from(stack);
        CatalystManager.addProgress(tool, stack, amount);
    }

    @Override
    public float getToolLightLevel(ItemStack stack) {
        if (!isInitializedTool(stack)) {
            return 0.0f;
        }
        ToolStack tool = ToolStack.from(stack);
        if (tool.getPersistentData().contains(LIGHT_LEVEL_OVERRIDE_KEY)) {
            return tool.getPersistentData().getInt(LIGHT_LEVEL_OVERRIDE_KEY);
        }
        return computeBaseLight(tool) + tool.getPersistentData().getInt(LIGHT_LEVEL_KEY);
    }

    @Override
    public int getToolBaseLight(ItemStack stack) {
        return isInitializedTool(stack) ? computeBaseLight(ToolStack.from(stack)) : 0;
    }

    private static int computeBaseLight(ToolStack tool) {
        int base = 10;
        for (MaterialVariant variant : tool.getMaterials()) {
            if (!variant.isUnknown()) {
                IMaterial material = variant.get();
                base += material.getTier() * 8;
            }
        }
        for (ModifierEntry entry : tool.getModifiers()) {
            base += entry.getLevel() * 3;
        }
        return Math.max(1, base);
    }

    @Override
    public int getToolInfusion(ItemStack stack) {
        return isInitializedTool(stack) ? ToolStack.from(stack).getPersistentData().getInt(LIGHT_LEVEL_KEY) : 0;
    }

    @Override
    public void setToolLightOverride(ItemStack stack, int value) {
        if (!isInitializedTool(stack)) {
            return;
        }
        ToolStack tool = ToolStack.from(stack);
        tool.getPersistentData().putInt(LIGHT_LEVEL_OVERRIDE_KEY, Math.max(1, value));
        tool.updateStack(stack);
    }

    @Override
    public void addToolInfusion(ItemStack stack, int amount) {
        if (!isInitializedTool(stack)) {
            return;
        }
        ToolStack tool = ToolStack.from(stack);
        int current = tool.getPersistentData().getInt(LIGHT_LEVEL_KEY);
        tool.getPersistentData().putInt(LIGHT_LEVEL_KEY, Math.max(0, current + amount));
        tool.updateStack(stack);
    }

    @Override
    public boolean hasToolLightOverride(ItemStack stack) {
        return isInitializedTool(stack) && ToolStack.from(stack).getPersistentData().contains(LIGHT_LEVEL_OVERRIDE_KEY);
    }

    @Override
    public void clearToolLightOverride(ItemStack stack) {
        if (!isInitializedTool(stack)) {
            return;
        }
        ToolStack tool = ToolStack.from(stack);
        tool.getPersistentData().remove(LIGHT_LEVEL_OVERRIDE_KEY);
        tool.updateStack(stack);
    }

    @Override
    public int getToolElementalMastery(ItemStack stack) {
        if (!isModifiableTool(stack)) {
            return 0;
        }
        ToolStack tool = ToolStack.from(stack);
        int mastery = 0;
        for (ModifierEntry entry : tool.getModifierList()) {
            if (entry.getModifier() instanceof ElementalMasteryModifier) {
                mastery += ElementalMasteryModifier.MASTERY_PER_LEVEL * entry.getLevel();
            }
        }
        return mastery;
    }

    @Override
    public byte getApModeCode(ItemStack stack) {
        if (!isInitializedTool(stack)) {
            return 0;
        }
        ToolStack tool = ToolStack.from(stack);
        if (!ModifierHelper.hasModifier(tool, AllPermittedModifier.class)) {
            return 0;
        }
        return AllPermittedModifier.MODE_YUN.equals(AllPermittedModifier.getMode(tool)) ? (byte) 2 : (byte) 1;
    }

    @Override
    public float getApForbidden(ItemStack stack) {
        return isInitializedTool(stack)
                ? ToolStack.from(stack).getPersistentData().getFloat(AllPermittedModifier.FORBIDDEN)
                : 0.0f;
    }

    @Override
    public int getApSinTicks(ItemStack stack) {
        return isInitializedTool(stack)
                ? ToolStack.from(stack).getPersistentData().getInt(AllPermittedModifier.SIN_TIMER)
                : 0;
    }

    @Override
    public int getApCombo(ItemStack stack) {
        return isInitializedTool(stack)
                ? ToolStack.from(stack).getPersistentData().getInt(AllPermittedModifier.COMBO)
                : 0;
    }

    @Override
    public int getEagerBuffTicks(Player player) {
        PlayerCombatProfile profile = PlayerCombatCapability.getOrNull(player);
        if (profile == null) {
            return 0;
        }
        long now = player.level().getGameTime();
        return profile.eagerBuffUntil() > now ? (int) (profile.eagerBuffUntil() - now) : 0;
    }

    @Override
    public int getEagerCooldownTicks(Player player) {
        PlayerCombatProfile profile = PlayerCombatCapability.getOrNull(player);
        if (profile == null) {
            return 0;
        }
        long now = player.level().getGameTime();
        return profile.eagerCooldownUntil() > now ? (int) (profile.eagerCooldownUntil() - now) : 0;
    }

    @Override
    public float modifyAbsorbed(Player player, float damageAmount, float absorbed) {
        for (ToolStack tool : allTools(player)) {
            for (ModifierEntry entry : tool.getModifierList()) {
                absorbed = entry.getHook(TcdexHooks.PLAYER_SHIELD)
                        .modifyAbsorbed(tool, entry, player, damageAmount, absorbed);
            }
        }
        return absorbed;
    }

    @Override
    public float modifyRegenRate(Player player, float rate) {
        for (ToolStack tool : allTools(player)) {
            for (ModifierEntry entry : tool.getModifierList()) {
                rate = entry.getHook(TcdexHooks.PLAYER_SHIELD)
                        .modifyRegenRate(tool, entry, player, rate);
            }
        }
        return rate;
    }

    @Override
    public float modifyBreakOverflow(Player player, DamageSource source, float overflow) {
        for (ToolStack tool : allTools(player)) {
            for (ModifierEntry entry : tool.getModifierList()) {
                overflow = entry.getHook(TcdexHooks.PLAYER_SHIELD_BREAK)
                        .modifyBreakOverflow(tool, entry, player, source, overflow);
            }
        }
        return overflow;
    }

    @Override
    public void onPlayerShieldBreak(Player player, DamageSource source, float overflow) {
        for (ToolStack tool : allTools(player)) {
            for (ModifierEntry entry : tool.getModifierList()) {
                entry.getHook(TcdexHooks.PLAYER_SHIELD_BREAK)
                        .onShieldBreak(tool, entry, player, source, overflow);
            }
        }
    }

    @Override
    public float modifyElementalDamage(ItemStack stack, Element element, float amount) {
        ToolStack tool = toolFrom(stack);
        if (tool == null) {
            return amount;
        }
        for (ModifierEntry entry : tool.getModifierList()) {
            amount = entry.getHook(TcdexHooks.ELEMENTAL_ATTACK)
                    .modifyElementalDamage(tool, entry, element, amount);
        }
        return amount;
    }

    @Override
    public float modifyShieldEfficiency(ItemStack stack, Element shieldElement, float efficiency) {
        ToolStack tool = toolFrom(stack);
        if (tool == null) {
            return efficiency;
        }
        for (ModifierEntry entry : tool.getModifierList()) {
            efficiency = entry.getHook(TcdexHooks.ELEMENTAL_ATTACK)
                    .modifyShieldEfficiency(tool, entry, shieldElement, efficiency);
        }
        return efficiency;
    }

    @Override
    public float modifyKineticDamage(ItemStack stack, LivingEntity target, float amount) {
        ToolStack tool = toolFrom(stack);
        if (tool == null) {
            return amount;
        }
        for (ModifierEntry entry : tool.getModifierList()) {
            amount = entry.getHook(TcdexHooks.KINETIC_ATTACK)
                    .modifyKineticDamage(tool, entry, target, amount);
        }
        return amount;
    }

    @Override
    public float modifyKineticShieldEfficiency(ItemStack stack, Element shieldElement, float efficiency) {
        ToolStack tool = toolFrom(stack);
        if (tool == null) {
            return efficiency;
        }
        for (ModifierEntry entry : tool.getModifierList()) {
            efficiency = entry.getHook(TcdexHooks.KINETIC_ATTACK)
                    .modifyKineticShieldEfficiency(tool, entry, shieldElement, efficiency);
        }
        return efficiency;
    }

    @Override
    public float modifyBreakExplosion(ItemStack stack, LivingEntity target, Element shieldElement, float damage) {
        ToolStack tool = toolFrom(stack);
        if (tool == null) {
            return damage;
        }
        for (ModifierEntry entry : tool.getModifierList()) {
            damage = entry.getHook(TcdexHooks.SHIELD_BREAK)
                    .modifyBreakExplosion(tool, entry, target, shieldElement, damage);
        }
        return damage;
    }

    @Override
    public void onShieldBreak(ItemStack stack, LivingEntity target, Element shieldElement, LivingEntity attacker) {
        ToolStack tool = toolFrom(stack);
        if (tool == null) {
            return;
        }
        for (ModifierEntry entry : tool.getModifierList()) {
            entry.getHook(TcdexHooks.SHIELD_BREAK)
                    .onShieldBreak(tool, entry, target, shieldElement, attacker);
        }
    }

    @Override
    public float modifyKeywordMultiplier(ItemStack stack, Element keyword, float multiplier) {
        ToolStack tool = toolFrom(stack);
        if (tool == null) {
            return multiplier;
        }
        for (ModifierEntry entry : tool.getModifierList()) {
            multiplier = entry.getHook(TcdexHooks.ELEMENTAL_KEYWORD)
                    .modifyKeywordMultiplier(tool, entry, keyword, multiplier);
        }
        return multiplier;
    }

    @Override
    public float modifyKeywordDamage(ItemStack stack, Element keyword, float damage) {
        ToolStack tool = toolFrom(stack);
        if (tool == null) {
            return damage;
        }
        for (ModifierEntry entry : tool.getModifierList()) {
            damage = entry.getHook(TcdexHooks.ELEMENTAL_KEYWORD)
                    .modifyKeywordDamage(tool, entry, keyword, damage);
        }
        return damage;
    }

    @Override
    public float modifyKeywordRadius(ItemStack stack, Element keyword, float radius) {
        ToolStack tool = toolFrom(stack);
        if (tool == null) {
            return radius;
        }
        for (ModifierEntry entry : tool.getModifierList()) {
            radius = entry.getHook(TcdexHooks.ELEMENTAL_KEYWORD)
                    .modifyKeywordRadius(tool, entry, keyword, radius);
        }
        return radius;
    }

    @Override
    public float modifyReactionAuraCost(ItemStack stack, ElementReaction reaction, float auraCost) {
        ToolStack tool = toolFrom(stack);
        if (tool == null) {
            return auraCost;
        }
        for (ModifierEntry entry : tool.getModifierList()) {
            auraCost = entry.getHook(TcdexHooks.REACTION)
                    .modifyReactionAuraCost(tool, entry, reaction, auraCost);
        }
        return auraCost;
    }

    @Override
    public float modifyReactionDuration(ItemStack stack, ElementReaction reaction, float duration) {
        ToolStack tool = toolFrom(stack);
        if (tool == null) {
            return duration;
        }
        for (ModifierEntry entry : tool.getModifierList()) {
            duration = entry.getHook(TcdexHooks.REACTION)
                    .modifyReactionDuration(tool, entry, reaction, duration);
        }
        return duration;
    }

    @Override
    public float modifyReactionRadius(ItemStack stack, ElementReaction reaction, float radius) {
        ToolStack tool = toolFrom(stack);
        if (tool == null) {
            return radius;
        }
        for (ModifierEntry entry : tool.getModifierList()) {
            radius = entry.getHook(TcdexHooks.REACTION)
                    .modifyReactionRadius(tool, entry, reaction, radius);
        }
        return radius;
    }

    @Override
    public float modifyReactionIntensity(ItemStack stack, ElementReaction reaction, float intensity) {
        ToolStack tool = toolFrom(stack);
        if (tool == null) {
            return intensity;
        }
        for (ModifierEntry entry : tool.getModifierList()) {
            intensity = entry.getHook(TcdexHooks.REACTION)
                    .modifyReactionIntensity(tool, entry, reaction, intensity);
        }
        return intensity;
    }

    @Override
    public float modifyReactionDamage(ItemStack stack, ElementReaction reaction, float damage) {
        ToolStack tool = toolFrom(stack);
        if (tool == null) {
            return damage;
        }
        for (ModifierEntry entry : tool.getModifierList()) {
            damage = entry.getHook(TcdexHooks.REACTION)
                    .modifyReactionDamage(tool, entry, reaction, damage);
        }
        return damage;
    }

    @Override
    public int modifyReactionCooldown(ItemStack stack, ElementReaction reaction, int cooldown) {
        ToolStack tool = toolFrom(stack);
        if (tool == null) {
            return cooldown;
        }
        for (ModifierEntry entry : tool.getModifierList()) {
            cooldown = entry.getHook(TcdexHooks.REACTION)
                    .modifyReactionCooldown(tool, entry, reaction, cooldown);
        }
        return cooldown;
    }

    @Override
    public void onReactionTriggered(ItemStack stack, LivingEntity target, ElementReaction reaction,
                                    @Nullable LivingEntity source, float intensity) {
        ToolStack tool = toolFrom(stack);
        if (tool == null) {
            return;
        }
        for (ModifierEntry entry : tool.getModifierList()) {
            entry.getHook(TcdexHooks.REACTION)
                    .onReactionTriggered(tool, entry, target, reaction, source, intensity);
        }
    }

    @Override
    public float modifyConcertoGain(ItemStack stack, Element element, ElementActionType actionType, float concerto) {
        ToolStack tool = toolFrom(stack);
        if (tool == null) {
            return concerto;
        }
        for (ModifierEntry entry : tool.getModifierList()) {
            concerto = entry.getHook(TcdexHooks.CHAIN)
                    .modifyConcertoGain(tool, entry, element, actionType, concerto);
        }
        return concerto;
    }

    @Override
    public float modifyChordDamage(ItemStack stack, ChordDescriptor chord, float damage) {
        ToolStack tool = toolFrom(stack);
        if (tool == null) {
            return damage;
        }
        for (ModifierEntry entry : tool.getModifierList()) {
            damage = entry.getHook(TcdexHooks.CHAIN).modifyChordDamage(tool, entry, chord, damage);
        }
        return damage;
    }

    @Override
    public float modifyChordRadius(ItemStack stack, ChordDescriptor chord, float radius) {
        ToolStack tool = toolFrom(stack);
        if (tool == null) {
            return radius;
        }
        for (ModifierEntry entry : tool.getModifierList()) {
            radius = entry.getHook(TcdexHooks.CHAIN).modifyChordRadius(tool, entry, chord, radius);
        }
        return radius;
    }

    @Override
    public int modifyChordCooldown(ItemStack stack, int cooldown) {
        ToolStack tool = toolFrom(stack);
        if (tool == null) {
            return cooldown;
        }
        for (ModifierEntry entry : tool.getModifierList()) {
            cooldown = entry.getHook(TcdexHooks.CHAIN).modifyChordCooldown(tool, entry, cooldown);
        }
        return cooldown;
    }

    @Override
    public int modifyFinaleBuffDuration(ItemStack stack, int duration) {
        ToolStack tool = toolFrom(stack);
        if (tool == null) {
            return duration;
        }
        for (ModifierEntry entry : tool.getModifierList()) {
            duration = entry.getHook(TcdexHooks.CHAIN).modifyFinaleBuffDuration(tool, entry, duration);
        }
        return duration;
    }

    @Override
    public float modifyFinisherDamage(ItemStack stack, float damage) {
        ToolStack tool = toolFrom(stack);
        if (tool == null) {
            return damage;
        }
        for (ModifierEntry entry : tool.getModifierList()) {
            damage = entry.getHook(TcdexHooks.CHAIN).modifyFinisherDamage(tool, entry, damage);
        }
        return damage;
    }

    @Override
    public float modifyFinisherRadius(ItemStack stack, float radius) {
        ToolStack tool = toolFrom(stack);
        if (tool == null) {
            return radius;
        }
        for (ModifierEntry entry : tool.getModifierList()) {
            radius = entry.getHook(TcdexHooks.CHAIN).modifyFinisherRadius(tool, entry, radius);
        }
        return radius;
    }

    @Override
    public void onChordRelease(ItemStack stack, LivingEntity player, ChordDescriptor chord, @Nullable LivingEntity center) {
        ToolStack tool = toolFrom(stack);
        if (tool == null) {
            return;
        }
        for (ModifierEntry entry : tool.getModifierList()) {
            entry.getHook(TcdexHooks.CHAIN).onChordRelease(tool, entry, player, chord, center);
        }
    }

    @Override
    public void onChainFinisher(ItemStack stack, LivingEntity player, LivingEntity target, ChordDescriptor chord) {
        ToolStack tool = toolFrom(stack);
        if (tool == null) {
            return;
        }
        for (ModifierEntry entry : tool.getModifierList()) {
            entry.getHook(TcdexHooks.CHAIN).onChainFinisher(tool, entry, player, target, chord);
        }
    }

    @Override
    public void onLivingDeath(LivingDeathEvent event, LivingEntity attacker, LivingEntity target) {
        Set<ToolStack> tools = new HashSet<>(2);
        ToolStack mainHand = Modifier.getHeldTool(attacker, InteractionHand.MAIN_HAND);
        ToolStack offHand = Modifier.getHeldTool(attacker, InteractionHand.OFF_HAND);
        if (mainHand != null) {
            tools.add(mainHand);
        }
        if (offHand != null) {
            tools.add(offHand);
        }
        for (ToolStack tool : tools) {
            for (ModifierEntry entry : tool.getModifierList()) {
                entry.getHook(TcdexHooks.KILLING_HOOK)
                        .onKillLivingTarget(tool, event, attacker, target, entry.getLevel());
            }
        }
    }

    private static List<ToolStack> allTools(Player player) {
        List<ToolStack> tools = new ArrayList<>(6);
        for (EquipmentSlot slot : EquipmentSlot.values()) {
            ItemStack stack = player.getItemBySlot(slot);
            ToolStack tool = toolFrom(stack);
            if (tool != null) {
                tools.add(tool);
            }
        }
        return tools;
    }

    @Nullable
    private static ToolStack toolFrom(ItemStack stack) {
        if (stack.isEmpty() || !(stack.getItem() instanceof IModifiable)) {
            return null;
        }
        ToolStack tool = ToolStack.from(stack);
        return tool.isBroken() ? null : tool;
    }
}
