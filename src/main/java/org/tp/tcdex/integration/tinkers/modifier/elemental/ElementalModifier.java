package org.tp.tcdex.integration.tinkers.modifier.elemental;

import net.minecraft.core.RegistryAccess;
import net.minecraft.network.chat.Component;
import net.minecraft.network.chat.TextColor;
import net.minecraft.resources.ResourceLocation;
import net.minecraft.server.level.ServerLevel;
import net.minecraft.util.RandomSource;
import net.minecraft.world.effect.MobEffectInstance;
import net.minecraft.world.effect.MobEffects;
import net.minecraft.world.entity.LivingEntity;
import net.minecraft.world.entity.player.Player;
import net.minecraft.world.entity.projectile.Projectile;
import net.minecraft.world.item.ItemStack;
import net.minecraft.world.item.TooltipFlag;
import net.minecraft.world.level.Level;
import net.minecraft.world.phys.EntityHitResult;
import net.minecraftforge.event.entity.living.LivingDeathEvent;
import org.tp.tcdex.api.element.Element;
import org.tp.tcdex.api.element.ElementRegistry;
import org.tp.tcdex.api.element.Elements;
import org.tp.tcdex.core.TcdexConstants;
import org.tp.tcdex.domain.element.ElementWeightRoller;
import org.tp.tcdex.domain.progression.TranscendenceService;
import org.tp.tcdex.integration.tinkers.modifier.ModifierExclusivity;
import org.tp.tcdex.integration.tinkers.modifier.base.TcdexBaseModifier;
import org.tp.tcdex.integration.tinkers.modifier.hook.TcdexHooks;
import org.tp.tcdex.state.entity.ElementalEntityAccess;
import slimeknights.mantle.client.TooltipKey;
import slimeknights.tconstruct.library.modifiers.ModifierEntry;
import slimeknights.tconstruct.library.modifiers.ModifierId;
import slimeknights.tconstruct.library.modifiers.ModifierManager;
import slimeknights.tconstruct.library.tools.context.ToolAttackContext;
import slimeknights.tconstruct.library.tools.nbt.IToolStackView;
import slimeknights.tconstruct.library.tools.nbt.ModDataNBT;
import slimeknights.tconstruct.library.tools.nbt.ModifierNBT;
import slimeknights.tconstruct.library.tools.nbt.ToolStack;

import javax.annotation.Nullable;
import java.util.List;

/**
 * 元素充能 (elemental)：武器打上本词条后随机固化一种可充能元素，命中叠加元素状态并触发关键词联动。
 */
public class ElementalModifier extends TcdexBaseModifier {

    public static final ResourceLocation ELEMENT_KEY = TcdexConstants.id("elemental_element");

    public static void registerModifier(ModifierManager.ModifierRegistrationEvent event) {
        event.registerStatic(new ModifierId(TcdexConstants.MODID, "elemental"), new ElementalModifier());
    }

    @Nullable
    public Element getElement(IToolStackView tool, RandomSource random) {
        Element element = parseElement(tool.getPersistentData().getString(ELEMENT_KEY));
        if (element == null) {
            element = ElementWeightRoller.rollChargeElement(random);
            if (element != null) {
                tool.getPersistentData().putString(ELEMENT_KEY, element.id());
            }
        }
        return element;
    }

    @Nullable
    public Element getElement(ModDataNBT persistentData, RandomSource random) {
        Element element = parseElement(persistentData.getString(ELEMENT_KEY));
        return element != null ? element : ElementWeightRoller.rollChargeElement(random);
    }

    @Override
    protected Component modifierGetDisplayName(IToolStackView tool, ModifierEntry modifier,
                                               Component name, RegistryAccess registryAccess) {
        Element element = parseElement(tool.getPersistentData().getString(ELEMENT_KEY));
        if (element != null) {
            return name.copy()
                    .append(" (")
                    .append(Component.translatable("modifier.tcdex.elemental.element." + element.id()))
                    .append(")");
        }
        return name;
    }

    @Override
    protected void modifierAddTooltip(IToolStackView tool, ModifierEntry modifier, @Nullable Player player,
                                      List<Component> tooltip, TooltipKey tooltipKey, TooltipFlag tooltipFlag) {
        Element element = parseElement(tool.getPersistentData().getString(ELEMENT_KEY));
        if (element != null) {
            Component elementName = Component.translatable("modifier.tcdex.elemental.element." + element.id())
                    .withStyle(style -> style.withColor(TextColor.fromRgb(element.color())));
            tooltip.add(Component.translatable("modifier.tcdex.elemental.tooltip.element", elementName));
        } else {
            tooltip.add(Component.translatable("modifier.tcdex.elemental.tooltip.uncharged"));
        }
    }

    @Override
    protected void modifierOnInventoryTick(IToolStackView tool, ModifierEntry modifier, Level world,
                                           LivingEntity holder, int itemSlot, boolean isSelected,
                                           boolean isCorrectSlot, ItemStack stack) {
        if (world.isClientSide) {
            return;
        }
        boolean wasCharged = parseElement(tool.getPersistentData().getString(ELEMENT_KEY)) != null;
        getElement(tool, world.random);
        if (!wasCharged && tool instanceof ToolStack toolStack) {
            toolStack.updateStack(stack);
        }
    }

    @Override
    public Component getDisplayName(int level) {
        return super.getDisplayName();
    }

    @Override
    protected Component modifierValidate(IToolStackView tool, ModifierEntry modifier) {
        return ModifierExclusivity.validate(tool, modifier);
    }

    @Nullable
    public static Element parseElement(@Nullable String id) {
        return id == null || id.isBlank()
                ? null
                : ElementRegistry.getElement(id.trim().toLowerCase(java.util.Locale.ROOT));
    }

    private static void applyElement(@Nullable IToolStackView tool, @Nullable LivingEntity attacker,
                                     @Nullable Element element, LivingEntity target) {
        if (element == null || target.level().isClientSide) {
            return;
        }
        if (target.level() instanceof ServerLevel serverLevel) {
            serverLevel.sendParticles(element.particle(),
                    target.getX(), target.getY() + 1.0, target.getZ(),
                    15, 0.3, 0.3, 0.3, 0.1);
        }

        float stacks = element.stacksPerHit();
        int duration = element.stateDuration();
        if (tool != null) {
            for (ModifierEntry entry : tool.getModifierList()) {
                stacks = entry.getHook(TcdexHooks.ELEMENTAL_STATE_APPLY)
                        .modifyStateStacks(tool, entry, element, stacks);
                duration = entry.getHook(TcdexHooks.ELEMENTAL_STATE_APPLY)
                        .modifyStateDuration(tool, entry, element, duration);
            }
        }
        if (attacker instanceof Player player) {
            stacks = TranscendenceService.applyStateMultiplier(player, stacks);
        }
        if (stacks > 0.0f && duration > 0) {
            ElementalEntityAccess.of(target).addElementState(element, stacks, duration);
        }
    }

    @Override
    protected void modifierAfterMeleeHit(IToolStackView tool, ModifierEntry modifier,
                                         ToolAttackContext context, float damageDealt) {
        LivingEntity attacker = context.getAttacker();
        LivingEntity target = context.getLivingTarget();
        if (attacker == null || target == null) {
            return;
        }
        applyElement(tool, attacker, getElement(tool, attacker.level().random), target);
    }

    @Override
    protected boolean modifierOnProjectileHitEntity(ModifierNBT modifiers, ModDataNBT persistentData,
                                                    ModifierEntry modifier, Projectile projectile,
                                                    EntityHitResult hit, @Nullable LivingEntity attacker,
                                                    @Nullable LivingEntity target) {
        if (attacker == null || target == null) {
            return false;
        }
        applyElement(null, attacker, getElement(persistentData, attacker.level().random), target);
        return false;
    }

    @Override
    protected void modifierOnKillLivingTarget(IToolStackView tool, LivingDeathEvent event,
                                              LivingEntity attacker, LivingEntity target, int level) {
        if (event.getSource().getEntity() != attacker || attacker.level().isClientSide) {
            return;
        }
        Element element = parseElement(tool.getPersistentData().getString(ELEMENT_KEY));
        if (Elements.STRAND.equals(element) && ElementalEntityAccess.of(target).getStacks(Elements.STRAND) > 0.0f) {
            attacker.addEffect(new MobEffectInstance(MobEffects.DAMAGE_RESISTANCE, 100, 0, false, true));
        }
    }
}
