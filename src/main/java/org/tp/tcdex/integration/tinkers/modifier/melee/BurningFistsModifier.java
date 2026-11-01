package org.tp.tcdex.integration.tinkers.modifier.melee;

import net.minecraft.resources.ResourceLocation;
import net.minecraft.world.entity.LivingEntity;
import net.minecraft.world.item.ItemStack;
import net.minecraft.world.level.Level;
import net.minecraftforge.event.entity.living.LivingDeathEvent;
import org.tp.tcdex.core.TcdexConstants;
import org.tp.tcdex.integration.tinkers.modifier.base.TcdexBaseModifier;
import slimeknights.tconstruct.library.modifiers.ModifierEntry;
import slimeknights.tconstruct.library.modifiers.ModifierId;
import slimeknights.tconstruct.library.modifiers.ModifierManager;
import slimeknights.tconstruct.library.tools.context.ToolAttackContext;
import slimeknights.tconstruct.library.tools.nbt.IToolContext;
import slimeknights.tconstruct.library.tools.nbt.IToolStackView;
import slimeknights.tconstruct.library.tools.nbt.ModDataNBT;
import slimeknights.tconstruct.library.tools.nbt.ToolStack;
import slimeknights.tconstruct.library.tools.stat.ModifierStatsBuilder;
import slimeknights.tconstruct.library.tools.stat.ToolStats;

/**
 * 燃烧之拳 (burning_fists)：近战击杀叠层（上限 5，每层近战伤害 +40%，2 秒衰减 1 层），2/3 级额外增加面板攻击力 +2/+4。
 */
public class BurningFistsModifier extends TcdexBaseModifier {

    private static final ResourceLocation STACKS_KEY = TcdexConstants.id("burning_fists_stacks");
    private static final ResourceLocation DECAY_KEY = TcdexConstants.id("burning_fists_decay");

    private static final int MAX_STACKS = 5;
    private static final float MELEE_BONUS_PER_STACK = 0.4f;
    private static final int DECAY_INTERVAL = 40;
    private static final float WEAPON_DAMAGE_LV2 = 2.0f;
    private static final float WEAPON_DAMAGE_LV3 = 4.0f;

    public static void registerModifier(ModifierManager.ModifierRegistrationEvent event) {
        event.registerStatic(new ModifierId(TcdexConstants.MODID, "burning_fists"), new BurningFistsModifier());
    }

    @Override
    protected float modifierMeleeDamage(IToolStackView tool, ModifierEntry modifier, ToolAttackContext context,
                                        float baseDamage, float damage) {
        int stacks = tool.getPersistentData().getInt(STACKS_KEY);
        if (stacks <= 0) {
            return damage;
        }
        return damage * (1.0f + stacks * MELEE_BONUS_PER_STACK);
    }

    @Override
    protected void modifierOnKillLivingTarget(IToolStackView tool, LivingDeathEvent event,
                                              LivingEntity attacker, LivingEntity target, int level) {
        if (event.getSource().getEntity() != attacker
                || event.getSource().getDirectEntity() != attacker
                || attacker.level().isClientSide) {
            return;
        }
        ModDataNBT data = tool.getPersistentData();
        data.putInt(STACKS_KEY, Math.min(MAX_STACKS, data.getInt(STACKS_KEY) + 1));
        data.putInt(DECAY_KEY, 0);
        if (tool instanceof ToolStack toolStack) {
            ItemStack main = attacker.getMainHandItem();
            if (!main.isEmpty() && main.getItem() == tool.getItem()) {
                toolStack.updateStack(main);
            } else {
                ItemStack off = attacker.getOffhandItem();
                if (!off.isEmpty() && off.getItem() == tool.getItem()) {
                    toolStack.updateStack(off);
                }
            }
        }
    }

    @Override
    protected void modifierOnInventoryTick(IToolStackView tool, ModifierEntry modifier, Level world,
                                           LivingEntity holder, int itemSlot, boolean isSelected,
                                           boolean isCorrectSlot, ItemStack stack) {
        if (world.isClientSide) {
            return;
        }
        ModDataNBT data = tool.getPersistentData();
        int stacks = data.getInt(STACKS_KEY);
        if (stacks <= 0) {
            return;
        }
        int timer = data.getInt(DECAY_KEY) + 1;
        if (timer < DECAY_INTERVAL) {
            data.putInt(DECAY_KEY, timer);
            return;
        }
        data.putInt(DECAY_KEY, 0);
        data.putInt(STACKS_KEY, stacks - 1);
        if (tool instanceof ToolStack toolStack) {
            toolStack.updateStack(stack);
        }
    }

    @Override
    protected void modifierAddToolStats(IToolContext context, ModifierEntry modifier, ModifierStatsBuilder builder) {
        if (modifier.getLevel() >= 2) {
            ToolStats.ATTACK_DAMAGE.add(builder, modifier.getLevel() >= 3 ? WEAPON_DAMAGE_LV3 : WEAPON_DAMAGE_LV2);
        }
    }
}
