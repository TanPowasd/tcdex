package org.tp.tcdex.integration.tinkers.modifier.base;

import net.minecraft.core.RegistryAccess;
import net.minecraft.network.chat.Component;
import net.minecraft.world.InteractionHand;
import net.minecraft.world.InteractionResult;
import net.minecraft.world.damagesource.DamageSource;
import net.minecraft.world.entity.EquipmentSlot;
import net.minecraft.world.entity.LivingEntity;
import net.minecraft.world.entity.ai.attributes.Attribute;
import net.minecraft.world.entity.ai.attributes.AttributeModifier;
import net.minecraft.world.entity.player.Player;
import net.minecraft.world.entity.projectile.Projectile;
import net.minecraft.world.item.ItemStack;
import net.minecraft.world.item.TooltipFlag;
import net.minecraft.world.item.UseAnim;
import net.minecraft.world.level.Level;
import net.minecraft.world.phys.BlockHitResult;
import net.minecraft.world.phys.EntityHitResult;
import net.minecraftforge.event.entity.living.LivingDeathEvent;
import org.tp.tcdex.api.chain.ChordDescriptor;
import org.tp.tcdex.api.chain.ElementActionType;
import org.tp.tcdex.api.element.Element;
import org.tp.tcdex.api.reaction.ElementReaction;
import org.tp.tcdex.integration.tinkers.modifier.hook.ChainModifierHook;
import org.tp.tcdex.integration.tinkers.modifier.hook.ElementalAttackModifierHook;
import org.tp.tcdex.integration.tinkers.modifier.hook.ElementalKeywordHook;
import org.tp.tcdex.integration.tinkers.modifier.hook.ElementalStateApplyHook;
import org.tp.tcdex.integration.tinkers.modifier.hook.KillingHook;
import org.tp.tcdex.integration.tinkers.modifier.hook.KineticAttackModifierHook;
import org.tp.tcdex.integration.tinkers.modifier.hook.PlayerShieldBreakHook;
import org.tp.tcdex.integration.tinkers.modifier.hook.PlayerShieldHook;
import org.tp.tcdex.integration.tinkers.modifier.hook.ReactionModifierHook;
import org.tp.tcdex.integration.tinkers.modifier.hook.ShieldBreakHook;
import org.tp.tcdex.integration.tinkers.modifier.hook.TcdexHooks;
import slimeknights.mantle.client.TooltipKey;
import slimeknights.tconstruct.library.modifiers.Modifier;
import slimeknights.tconstruct.library.modifiers.ModifierEntry;
import slimeknights.tconstruct.library.modifiers.ModifierHooks;
import slimeknights.tconstruct.library.modifiers.hook.behavior.AttributesModifierHook;
import slimeknights.tconstruct.library.modifiers.hook.build.ToolStatsModifierHook;
import slimeknights.tconstruct.library.modifiers.hook.build.ValidateModifierHook;
import slimeknights.tconstruct.library.modifiers.hook.combat.MeleeDamageModifierHook;
import slimeknights.tconstruct.library.modifiers.hook.combat.MeleeHitModifierHook;
import slimeknights.tconstruct.library.modifiers.hook.display.DisplayNameModifierHook;
import slimeknights.tconstruct.library.modifiers.hook.display.TooltipModifierHook;
import slimeknights.tconstruct.library.modifiers.hook.interaction.GeneralInteractionModifierHook;
import slimeknights.tconstruct.library.modifiers.hook.interaction.InteractionSource;
import slimeknights.tconstruct.library.modifiers.hook.interaction.InventoryTickModifierHook;
import slimeknights.tconstruct.library.modifiers.hook.ranged.ProjectileHitModifierHook;
import slimeknights.tconstruct.library.module.ModuleHookMap;
import slimeknights.tconstruct.library.tools.context.ToolAttackContext;
import slimeknights.tconstruct.library.tools.nbt.IToolContext;
import slimeknights.tconstruct.library.tools.nbt.IToolStackView;
import slimeknights.tconstruct.library.tools.nbt.ModDataNBT;
import slimeknights.tconstruct.library.tools.nbt.ModifierNBT;
import slimeknights.tconstruct.library.tools.stat.ModifierStatsBuilder;

import javax.annotation.Nullable;
import java.util.List;
import java.util.function.BiConsumer;

/**
 * TCDEX v2 精简匠魂词条基类。
 *
 * <p>仅实现并挂载 TCDEX 战斗、属性、显示、交互与弹射物实际所需的原生 Hook 及全部 10 个 {@link TcdexHooks}，
 * 剔除了旧版 35+ 个从不生效的挖掘/鞘翅/剪刀/弹弓空转 Hook，消除无谓的每帧工具 Hook 派发开销。</p>
 */
public abstract class TcdexBaseModifier extends Modifier implements
        AttributesModifierHook,
        ToolStatsModifierHook,
        ValidateModifierHook,
        MeleeDamageModifierHook,
        MeleeHitModifierHook,
        DisplayNameModifierHook,
        TooltipModifierHook,
        GeneralInteractionModifierHook,
        InventoryTickModifierHook,
        ProjectileHitModifierHook,
        KillingHook,
        ElementalAttackModifierHook,
        KineticAttackModifierHook,
        ShieldBreakHook,
        PlayerShieldHook,
        PlayerShieldBreakHook,
        ElementalStateApplyHook,
        ElementalKeywordHook,
        ReactionModifierHook,
        ChainModifierHook {

    @Override
    protected void registerHooks(ModuleHookMap.Builder hookBuilder) {
        super.registerHooks(hookBuilder);
        hookBuilder.addHook(this,
                ModifierHooks.ATTRIBUTES,
                ModifierHooks.TOOL_STATS,
                ModifierHooks.VALIDATE,
                ModifierHooks.VALIDATE_UPGRADE,
                ModifierHooks.MELEE_DAMAGE,
                ModifierHooks.MONSTER_MELEE_DAMAGE,
                ModifierHooks.MELEE_HIT,
                ModifierHooks.DISPLAY_NAME,
                ModifierHooks.TOOLTIP,
                ModifierHooks.GENERAL_INTERACT,
                ModifierHooks.INVENTORY_TICK,
                ModifierHooks.PROJECTILE_HIT,
                TcdexHooks.KILLING_HOOK,
                TcdexHooks.ELEMENTAL_ATTACK,
                TcdexHooks.KINETIC_ATTACK,
                TcdexHooks.SHIELD_BREAK,
                TcdexHooks.PLAYER_SHIELD,
                TcdexHooks.PLAYER_SHIELD_BREAK,
                TcdexHooks.ELEMENTAL_STATE_APPLY,
                TcdexHooks.ELEMENTAL_KEYWORD,
                TcdexHooks.REACTION,
                TcdexHooks.CHAIN
        );
    }

    // ===== 原生匠魂 Hook 桥接 =====

    @Override
    public void addAttributes(IToolStackView tool, ModifierEntry modifier, EquipmentSlot slot,
                              BiConsumer<Attribute, AttributeModifier> consumer) {
        modifierAddAttributes(tool, modifier, slot, consumer);
    }

    @Override
    public void addToolStats(IToolContext context, ModifierEntry modifier, ModifierStatsBuilder builder) {
        modifierAddToolStats(context, modifier, builder);
    }

    @Override
    @Nullable
    public Component validate(IToolStackView tool, ModifierEntry modifier) {
        return modifierValidate(tool, modifier);
    }

    @Override
    public float getMeleeDamage(IToolStackView tool, ModifierEntry modifier, ToolAttackContext context,
                                float baseDamage, float damage) {
        return modifierMeleeDamage(tool, modifier, context, baseDamage, damage);
    }

    @Override
    public float beforeMeleeHit(IToolStackView tool, ModifierEntry modifier, ToolAttackContext context,
                                float damage, float baseKnockback, float knockback) {
        return modifierBeforeMeleeHit(tool, modifier, context, damage, baseKnockback, knockback);
    }

    @Override
    public void afterMeleeHit(IToolStackView tool, ModifierEntry modifier, ToolAttackContext context, float damageDealt) {
        modifierAfterMeleeHit(tool, modifier, context, damageDealt);
    }

    @Override
    public void failedMeleeHit(IToolStackView tool, ModifierEntry modifier, ToolAttackContext context, float damage) {
        modifierFailedMeleeHit(tool, modifier, context, damage);
    }

    @Override
    public Component getDisplayName(IToolStackView tool, ModifierEntry modifier, Component name, RegistryAccess registryAccess) {
        return modifierGetDisplayName(tool, modifier, name, registryAccess);
    }

    @Override
    public void addTooltip(IToolStackView tool, ModifierEntry modifier, @Nullable Player player,
                           List<Component> tooltip, TooltipKey tooltipKey, TooltipFlag tooltipFlag) {
        modifierAddTooltip(tool, modifier, player, tooltip, tooltipKey, tooltipFlag);
    }

    @Override
    public InteractionResult onToolUse(IToolStackView tool, ModifierEntry modifier, Player player,
                                       InteractionHand hand, InteractionSource source) {
        return modifierOnToolUse(tool, modifier, player, hand, source);
    }

    @Override
    public void onUsingTick(IToolStackView tool, ModifierEntry modifier, LivingEntity entity, int timeLeft) {
        modifierOnUsingTick(tool, modifier, entity, timeLeft);
    }

    @Override
    public void onStoppedUsing(IToolStackView tool, ModifierEntry modifier, LivingEntity entity, int timeLeft) {
        modifierOnStoppedUsing(tool, modifier, entity, timeLeft);
    }

    @Override
    public void onFinishUsing(IToolStackView tool, ModifierEntry modifier, LivingEntity entity) {
        modifierOnFinishUsing(tool, modifier, entity);
    }

    @Override
    public int getUseDuration(IToolStackView tool, ModifierEntry modifier) {
        return modifierGetUseDuration(tool, modifier);
    }

    @Override
    public UseAnim getUseAction(IToolStackView tool, ModifierEntry modifier) {
        return modifierGetUseAction(tool, modifier);
    }

    @Override
    public void onInventoryTick(IToolStackView tool, ModifierEntry modifier, Level world, LivingEntity holder,
                                int itemSlot, boolean isSelected, boolean isCorrectSlot, ItemStack stack) {
        modifierOnInventoryTick(tool, modifier, world, holder, itemSlot, isSelected, isCorrectSlot, stack);
    }

    @Override
    public boolean onProjectileHitEntity(ModifierNBT modifiers, ModDataNBT persistentData, ModifierEntry modifier,
                                         Projectile projectile, EntityHitResult hit,
                                         @Nullable LivingEntity attacker, @Nullable LivingEntity target) {
        return modifierOnProjectileHitEntity(modifiers, persistentData, modifier, projectile, hit, attacker, target);
    }

    @Override
    public boolean onProjectileHitsBlock(ModifierNBT modifiers, ModDataNBT persistentData, ModifierEntry modifier,
                                         Projectile projectile, BlockHitResult hit, @Nullable LivingEntity attacker) {
        return false;
    }

    // ===== TCDEX 自定义 Hook 桥接 =====

    @Override
    public void onKillLivingTarget(IToolStackView tool, LivingDeathEvent event,
                                   LivingEntity attacker, LivingEntity target, int level) {
        modifierOnKillLivingTarget(tool, event, attacker, target, level);
    }

    @Override
    public float modifyElementalDamage(IToolStackView tool, ModifierEntry modifier, Element element, float amount) {
        return modifierModifyElementalDamage(tool, modifier, element, amount);
    }

    @Override
    public float modifyShieldEfficiency(IToolStackView tool, ModifierEntry modifier, Element shieldElement, float efficiency) {
        return modifierModifyShieldEfficiency(tool, modifier, shieldElement, efficiency);
    }

    @Override
    public float modifyKineticDamage(IToolStackView tool, ModifierEntry modifier, LivingEntity target, float amount) {
        return modifierModifyKineticDamage(tool, modifier, target, amount);
    }

    @Override
    public float modifyKineticShieldEfficiency(IToolStackView tool, ModifierEntry modifier, Element shieldElement, float efficiency) {
        return modifierModifyKineticShieldEfficiency(tool, modifier, shieldElement, efficiency);
    }

    @Override
    public float modifyBreakExplosion(IToolStackView tool, ModifierEntry modifier, LivingEntity target, Element shieldElement, float damage) {
        return modifierModifyBreakExplosion(tool, modifier, target, shieldElement, damage);
    }

    @Override
    public void onShieldBreak(IToolStackView tool, ModifierEntry modifier, LivingEntity target, Element shieldElement, @Nullable LivingEntity attacker) {
        modifierOnShieldBreak(tool, modifier, target, shieldElement, attacker);
    }

    @Override
    public float modifyAbsorbed(IToolStackView tool, ModifierEntry modifier, Player player, float damageAmount, float absorbed) {
        return modifierModifyAbsorbed(tool, modifier, player, damageAmount, absorbed);
    }

    @Override
    public float modifyRegenRate(IToolStackView tool, ModifierEntry modifier, Player player, float rate) {
        return modifierModifyRegenRate(tool, modifier, player, rate);
    }

    @Override
    public float modifyBreakOverflow(IToolStackView tool, ModifierEntry modifier, Player player, DamageSource source, float overflow) {
        return modifierModifyBreakOverflow(tool, modifier, player, source, overflow);
    }

    @Override
    public void onShieldBreak(IToolStackView tool, ModifierEntry modifier, Player player, DamageSource source, float overflow) {
        modifierOnShieldBreak(tool, modifier, player, source, overflow);
    }

    @Override
    public float modifyStateStacks(IToolStackView tool, ModifierEntry modifier, Element element, float stacks) {
        return modifierModifyStateStacks(tool, modifier, element, stacks);
    }

    @Override
    public int modifyStateDuration(IToolStackView tool, ModifierEntry modifier, Element element, int duration) {
        return modifierModifyStateDuration(tool, modifier, element, duration);
    }

    @Override
    public float modifyKeywordMultiplier(IToolStackView tool, ModifierEntry modifier, Element keyword, float multiplier) {
        return modifierModifyKeywordMultiplier(tool, modifier, keyword, multiplier);
    }

    @Override
    public float modifyKeywordDamage(IToolStackView tool, ModifierEntry modifier, Element keyword, float damage) {
        return modifierModifyKeywordDamage(tool, modifier, keyword, damage);
    }

    @Override
    public float modifyKeywordRadius(IToolStackView tool, ModifierEntry modifier, Element keyword, float radius) {
        return modifierModifyKeywordRadius(tool, modifier, keyword, radius);
    }

    @Override
    public float modifyReactionAuraCost(IToolStackView tool, ModifierEntry modifier, ElementReaction reaction, float auraCost) {
        return modifierModifyReactionAuraCost(tool, modifier, reaction, auraCost);
    }

    @Override
    public float modifyReactionDuration(IToolStackView tool, ModifierEntry modifier, ElementReaction reaction, float duration) {
        return modifierModifyReactionDuration(tool, modifier, reaction, duration);
    }

    @Override
    public float modifyReactionRadius(IToolStackView tool, ModifierEntry modifier, ElementReaction reaction, float radius) {
        return modifierModifyReactionRadius(tool, modifier, reaction, radius);
    }

    @Override
    public float modifyReactionIntensity(IToolStackView tool, ModifierEntry modifier, ElementReaction reaction, float intensity) {
        return modifierModifyReactionIntensity(tool, modifier, reaction, intensity);
    }

    @Override
    public float modifyReactionDamage(IToolStackView tool, ModifierEntry modifier, ElementReaction reaction, float damage) {
        return modifierModifyReactionDamage(tool, modifier, reaction, damage);
    }

    @Override
    public int modifyReactionCooldown(IToolStackView tool, ModifierEntry modifier, ElementReaction reaction, int cooldown) {
        return modifierModifyReactionCooldown(tool, modifier, reaction, cooldown);
    }

    @Override
    public void onReactionTriggered(IToolStackView tool, ModifierEntry modifier, LivingEntity target,
                                    ElementReaction reaction, @Nullable LivingEntity source, float finalIntensity) {
        modifierOnReactionTriggered(tool, modifier, target, reaction, source, finalIntensity);
    }

    @Override
    public float modifyConcertoGain(IToolStackView tool, ModifierEntry modifier,
                                    Element element, ElementActionType actionType, float concerto) {
        return modifierModifyConcertoGain(tool, modifier, element, actionType, concerto);
    }

    @Override
    public float modifyChordDamage(IToolStackView tool, ModifierEntry modifier, ChordDescriptor chord, float damage) {
        return modifierModifyChordDamage(tool, modifier, chord, damage);
    }

    @Override
    public float modifyChordRadius(IToolStackView tool, ModifierEntry modifier, ChordDescriptor chord, float radius) {
        return modifierModifyChordRadius(tool, modifier, chord, radius);
    }

    @Override
    public int modifyChordCooldown(IToolStackView tool, ModifierEntry modifier, int cooldown) {
        return modifierModifyChordCooldown(tool, modifier, cooldown);
    }

    @Override
    public int modifyFinaleBuffDuration(IToolStackView tool, ModifierEntry modifier, int duration) {
        return modifierModifyFinaleBuffDuration(tool, modifier, duration);
    }

    @Override
    public float modifyFinisherDamage(IToolStackView tool, ModifierEntry modifier, float damage) {
        return modifierModifyFinisherDamage(tool, modifier, damage);
    }

    @Override
    public float modifyFinisherRadius(IToolStackView tool, ModifierEntry modifier, float radius) {
        return modifierModifyFinisherRadius(tool, modifier, radius);
    }

    @Override
    public void onChordRelease(IToolStackView tool, ModifierEntry modifier,
                               LivingEntity player, ChordDescriptor chord, @Nullable LivingEntity center) {
        modifierOnChordRelease(tool, modifier, player, chord, center);
    }

    @Override
    public void onChainFinisher(IToolStackView tool, ModifierEntry modifier,
                                LivingEntity player, LivingEntity target, ChordDescriptor chord) {
        modifierOnChainFinisher(tool, modifier, player, target, chord);
    }

    // ===== 子类按需覆写的模板方法 =====

    protected void modifierAddAttributes(IToolStackView tool, ModifierEntry modifier, EquipmentSlot slot,
                                         BiConsumer<Attribute, AttributeModifier> consumer) {}
    protected void modifierAddToolStats(IToolContext context, ModifierEntry modifier, ModifierStatsBuilder builder) {}
    @Nullable
    protected Component modifierValidate(IToolStackView tool, ModifierEntry modifier) { return null; }
    protected float modifierMeleeDamage(IToolStackView tool, ModifierEntry modifier, ToolAttackContext context,
                                        float baseDamage, float damage) { return damage; }
    protected float modifierBeforeMeleeHit(IToolStackView tool, ModifierEntry modifier, ToolAttackContext context,
                                           float damage, float baseKnockback, float knockback) { return knockback; }
    protected void modifierAfterMeleeHit(IToolStackView tool, ModifierEntry modifier, ToolAttackContext context, float damageDealt) {}
    protected void modifierFailedMeleeHit(IToolStackView tool, ModifierEntry modifier, ToolAttackContext context, float damage) {}
    protected Component modifierGetDisplayName(IToolStackView tool, ModifierEntry modifier, Component name, RegistryAccess registryAccess) { return name; }
    protected void modifierAddTooltip(IToolStackView tool, ModifierEntry modifier, @Nullable Player player,
                                      List<Component> tooltip, TooltipKey tooltipKey, TooltipFlag tooltipFlag) {}
    protected InteractionResult modifierOnToolUse(IToolStackView tool, ModifierEntry modifier, Player player,
                                                  InteractionHand hand, InteractionSource source) { return InteractionResult.PASS; }
    protected void modifierOnUsingTick(IToolStackView tool, ModifierEntry modifier, LivingEntity entity, int timeLeft) {}
    protected void modifierOnStoppedUsing(IToolStackView tool, ModifierEntry modifier, LivingEntity entity, int timeLeft) {}
    protected void modifierOnFinishUsing(IToolStackView tool, ModifierEntry modifier, LivingEntity entity) {}
    protected int modifierGetUseDuration(IToolStackView tool, ModifierEntry modifier) { return 0; }
    protected UseAnim modifierGetUseAction(IToolStackView tool, ModifierEntry modifier) { return UseAnim.NONE; }
    protected void modifierOnInventoryTick(IToolStackView tool, ModifierEntry modifier, Level world, LivingEntity holder,
                                           int itemSlot, boolean isSelected, boolean isCorrectSlot, ItemStack stack) {}
    protected boolean modifierOnProjectileHitEntity(ModifierNBT modifiers, ModDataNBT persistentData, ModifierEntry modifier,
                                                    Projectile projectile, EntityHitResult hit,
                                                    @Nullable LivingEntity attacker, @Nullable LivingEntity target) { return false; }

    protected void modifierOnKillLivingTarget(IToolStackView tool, LivingDeathEvent event,
                                              LivingEntity attacker, LivingEntity target, int level) {}
    protected float modifierModifyElementalDamage(IToolStackView tool, ModifierEntry modifier, Element element, float amount) { return amount; }
    protected float modifierModifyShieldEfficiency(IToolStackView tool, ModifierEntry modifier, Element shieldElement, float efficiency) { return efficiency; }
    protected float modifierModifyKineticDamage(IToolStackView tool, ModifierEntry modifier, LivingEntity target, float amount) { return amount; }
    protected float modifierModifyKineticShieldEfficiency(IToolStackView tool, ModifierEntry modifier, Element shieldElement, float efficiency) { return efficiency; }
    protected float modifierModifyBreakExplosion(IToolStackView tool, ModifierEntry modifier, LivingEntity target, Element shieldElement, float damage) { return damage; }
    protected void modifierOnShieldBreak(IToolStackView tool, ModifierEntry modifier, LivingEntity target, Element shieldElement, @Nullable LivingEntity attacker) {}
    protected float modifierModifyAbsorbed(IToolStackView tool, ModifierEntry modifier, Player player, float damageAmount, float absorbed) { return absorbed; }
    protected float modifierModifyRegenRate(IToolStackView tool, ModifierEntry modifier, Player player, float rate) { return rate; }
    protected float modifierModifyBreakOverflow(IToolStackView tool, ModifierEntry modifier, Player player, DamageSource source, float overflow) { return overflow; }
    protected void modifierOnShieldBreak(IToolStackView tool, ModifierEntry modifier, Player player, DamageSource source, float overflow) {}
    protected float modifierModifyStateStacks(IToolStackView tool, ModifierEntry modifier, Element element, float stacks) { return stacks; }
    protected int modifierModifyStateDuration(IToolStackView tool, ModifierEntry modifier, Element element, int duration) { return duration; }
    protected float modifierModifyKeywordMultiplier(IToolStackView tool, ModifierEntry modifier, Element keyword, float multiplier) { return multiplier; }
    protected float modifierModifyKeywordDamage(IToolStackView tool, ModifierEntry modifier, Element keyword, float damage) { return damage; }
    protected float modifierModifyKeywordRadius(IToolStackView tool, ModifierEntry modifier, Element keyword, float radius) { return radius; }
    protected float modifierModifyReactionAuraCost(IToolStackView tool, ModifierEntry modifier, ElementReaction reaction, float auraCost) { return auraCost; }
    protected float modifierModifyReactionDuration(IToolStackView tool, ModifierEntry modifier, ElementReaction reaction, float duration) { return duration; }
    protected float modifierModifyReactionRadius(IToolStackView tool, ModifierEntry modifier, ElementReaction reaction, float radius) { return radius; }
    protected float modifierModifyReactionIntensity(IToolStackView tool, ModifierEntry modifier, ElementReaction reaction, float intensity) { return intensity; }
    protected float modifierModifyReactionDamage(IToolStackView tool, ModifierEntry modifier, ElementReaction reaction, float damage) { return damage; }
    protected int modifierModifyReactionCooldown(IToolStackView tool, ModifierEntry modifier, ElementReaction reaction, int cooldown) { return cooldown; }
    protected void modifierOnReactionTriggered(IToolStackView tool, ModifierEntry modifier, LivingEntity target,
                                               ElementReaction reaction, @Nullable LivingEntity source, float finalIntensity) {}
    protected float modifierModifyConcertoGain(IToolStackView tool, ModifierEntry modifier,
                                               Element element, ElementActionType actionType, float concerto) { return concerto; }
    protected float modifierModifyChordDamage(IToolStackView tool, ModifierEntry modifier, ChordDescriptor chord, float damage) { return damage; }
    protected float modifierModifyChordRadius(IToolStackView tool, ModifierEntry modifier, ChordDescriptor chord, float radius) { return radius; }
    protected int modifierModifyChordCooldown(IToolStackView tool, ModifierEntry modifier, int cooldown) { return cooldown; }
    protected int modifierModifyFinaleBuffDuration(IToolStackView tool, ModifierEntry modifier, int duration) { return duration; }
    protected float modifierModifyFinisherDamage(IToolStackView tool, ModifierEntry modifier, float damage) { return damage; }
    protected float modifierModifyFinisherRadius(IToolStackView tool, ModifierEntry modifier, float radius) { return radius; }
    protected void modifierOnChordRelease(IToolStackView tool, ModifierEntry modifier,
                                          LivingEntity player, ChordDescriptor chord, @Nullable LivingEntity center) {}
    protected void modifierOnChainFinisher(IToolStackView tool, ModifierEntry modifier,
                                           LivingEntity player, LivingEntity target, ChordDescriptor chord) {}
}
