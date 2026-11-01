package org.tp.tcdex.domain.reaction;

import net.minecraft.world.entity.LivingEntity;
import net.minecraft.world.entity.player.Player;
import net.minecraft.world.item.ItemStack;
import org.tp.tcdex.api.reaction.ElementReaction;
import org.tp.tcdex.api.reaction.ReactionType;
import org.tp.tcdex.api.spi.ToolBridge;

import javax.annotation.Nullable;

/**
 * 元素反应数值缩放管线（匠魂 REACTION Hook → 武器催化等级 → 标量元素精通 → 亲和共鸣 → 元素精通树 → 模块调整）。
 */
public final class ReactionScalarPipeline {

    private ReactionScalarPipeline() {
    }

    public static ElementReaction applyExternal(@Nullable LivingEntity source, ElementReaction base) {
        if (!(source instanceof Player player)) {
            return base;
        }
        float damage = base.damage();
        float duration = base.duration();
        float radius = base.radius();
        float intensity = base.intensity();
        float auraCost = base.auraCost();
        int cooldown = base.cooldownTicks();

        if (ToolBridge.isActive()) {
            ToolBridge bridge = ToolBridge.get();
            for (ItemStack stack : bridge.heldUsableTools(player)) {
                auraCost = bridge.modifyReactionAuraCost(stack, base, auraCost);
                duration = bridge.modifyReactionDuration(stack, base, duration);
                radius = bridge.modifyReactionRadius(stack, base, radius);
                intensity = bridge.modifyReactionIntensity(stack, base, intensity);
                damage = bridge.modifyReactionDamage(stack, base, damage);
                cooldown = bridge.modifyReactionCooldown(stack, base, cooldown);

                int catalystLevel = bridge.getCatalystLevel(stack);
                if (catalystLevel > 0) {
                    duration *= 1.0f + catalystLevel * 0.05f;
                    radius += catalystLevel * 0.5f;
                    damage *= 1.0f + catalystLevel * 0.10f;
                    cooldown -= catalystLevel * 2;
                }
            }
        }

        ReactionPlayerBridge pBridge = ReactionPlayerBridge.get();
        auraCost *= pBridge.scalarMasteryAuraCostMult(player);
        duration *= pBridge.scalarMasteryDurationMult(player);
        radius += pBridge.scalarMasteryRadiusBonus(player);
        if (isDamageScaled(base.type())) {
            damage *= pBridge.scalarMasteryDamageMult(player);
            damage *= pBridge.resonanceReactionDamageMult(player)
                    * pBridge.treeReactionDamageMult(player, base.auraElement(), base.triggerElement());
        }
        cooldown = Math.round(cooldown * pBridge.scalarMasteryCooldownMult(player));
        duration *= pBridge.resonanceStatusDurationMult(player)
                * pBridge.treeStatusDurationMult(player, base.auraElement())
                * pBridge.treeStatusDurationMult(player, base.triggerElement());

        if (!Float.isFinite(auraCost) || !Float.isFinite(damage)
                || !Float.isFinite(radius) || !Float.isFinite(intensity) || !Float.isFinite(duration)) {
            return null;
        }
        return base.withAdjusted(auraCost, cooldown, Math.round(duration), radius, intensity, damage);
    }

    public static ElementReaction applyModule(ReactionModule module, ReactionContext context) {
        ElementReaction base = context.reaction();
        float damage = module.modifyDamage(context, base.damage());
        int duration = module.modifyDuration(context, base.duration());
        float radius = module.modifyRadius(context, base.radius());
        float intensity = module.modifyIntensity(context, base.intensity());
        float auraCost = module.modifyAuraCost(context, base.auraCost());
        int cooldown = module.modifyCooldown(context, base.cooldownTicks());

        if (!Float.isFinite(auraCost) || !Float.isFinite(damage)
                || !Float.isFinite(radius) || !Float.isFinite(intensity)) {
            return null;
        }
        return base.withAdjusted(auraCost, cooldown, duration, radius, intensity, damage);
    }

    private static boolean isDamageScaled(ReactionType type) {
        return type == ReactionType.DAMAGE || type == ReactionType.LEECH || type == ReactionType.NOVA;
    }
}
