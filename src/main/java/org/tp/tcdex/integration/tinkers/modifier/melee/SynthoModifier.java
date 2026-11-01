package org.tp.tcdex.integration.tinkers.modifier.melee;

import net.minecraft.network.chat.Component;
import net.minecraft.world.entity.LivingEntity;
import net.minecraft.world.entity.player.Player;
import net.minecraftforge.event.entity.living.LivingDeathEvent;
import org.tp.tcdex.core.TcdexConstants;
import org.tp.tcdex.domain.element.ElementResistanceService;
import org.tp.tcdex.integration.tinkers.modifier.base.TcdexBaseModifier;
import slimeknights.tconstruct.library.modifiers.ModifierEntry;
import slimeknights.tconstruct.library.modifiers.ModifierId;
import slimeknights.tconstruct.library.modifiers.ModifierManager;
import slimeknights.tconstruct.library.tools.context.ToolAttackContext;
import slimeknights.tconstruct.library.tools.nbt.IToolStackView;
import slimeknights.tconstruct.tools.stats.ToolType;

/**
 * 合成感受器 (synthetic_hands)：4 格内有 ≥ 3 名敌对生物包围时近战伤害 ×3，近战击杀回复 2 点生命。
 */
public class SynthoModifier extends TcdexBaseModifier {

    public static final ToolType[] CAN_BE_USE_ON_TYPES = {ToolType.MELEE};

    private static final float RADIUS = 4.0f;
    private static final int TRIGGER_ENEMIES = 3;
    private static final float SURROUNDED_BONUS = 3.0f;
    private static final float HEAL_AMOUNT = 2.0f;

    public static void registerModifier(ModifierManager.ModifierRegistrationEvent event) {
        event.registerStatic(new ModifierId(TcdexConstants.MODID, "synthetic_hands"), new SynthoModifier());
    }

    @Override
    public Component getDisplayName(int level) {
        return super.getDisplayName();
    }

    @Override
    protected float modifierMeleeDamage(IToolStackView tool, ModifierEntry modifier, ToolAttackContext context,
                                        float baseDamage, float damage) {
        if (!canModified(tool)) {
            return damage;
        }
        LivingEntity attacker = context.getAttacker();
        if (attacker == null || attacker.level().isClientSide) {
            return damage;
        }
        if (countNearbyEnemies(attacker) >= TRIGGER_ENEMIES) {
            return damage * SURROUNDED_BONUS;
        }
        return damage;
    }

    @Override
    protected void modifierOnKillLivingTarget(IToolStackView tool, LivingDeathEvent event,
                                              LivingEntity attacker, LivingEntity target, int level) {
        if (!canModified(tool) || event.getSource().getEntity() != attacker || attacker.level().isClientSide) {
            return;
        }
        attacker.heal(HEAL_AMOUNT);
    }

    private static int countNearbyEnemies(LivingEntity self) {
        return self.level().getEntitiesOfClass(
                LivingEntity.class,
                self.getBoundingBox().inflate(RADIUS),
                e -> e != self && e.isAlive() && !(e instanceof Player) && ElementResistanceService.isMonster(e)
        ).size();
    }

    private static boolean canModified(IToolStackView tool) {
        return ToolType.from(tool.getItem(), CAN_BE_USE_ON_TYPES) != null;
    }
}
