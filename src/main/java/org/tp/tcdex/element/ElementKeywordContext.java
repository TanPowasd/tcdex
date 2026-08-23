package org.tp.tcdex.element;

import net.minecraft.world.entity.LivingEntity;
import net.minecraft.world.item.ItemStack;

import javax.annotation.Nullable;
import java.util.function.UnaryOperator;

/**
 * 关键词处理器上下文。
 */
public final class ElementKeywordContext {

    private final LivingEntity target;
    @Nullable
    private final LivingEntity attacker;
    @Nullable
    private final ItemStack tool;
    private final Element element;
    private final float amount;
    private final UnaryOperator<Float> hookMultiplier;
    private final UnaryOperator<Float> damageModifier;
    private final UnaryOperator<Float> radiusModifier;

    public ElementKeywordContext(LivingEntity target, @Nullable LivingEntity attacker,
                                 @Nullable ItemStack tool, Element element, float amount,
                                 UnaryOperator<Float> hookMultiplier,
                                 UnaryOperator<Float> damageModifier,
                                 UnaryOperator<Float> radiusModifier) {
        this.target = target;
        this.attacker = attacker;
        this.tool = tool;
        this.element = element;
        this.amount = amount;
        this.hookMultiplier = hookMultiplier;
        this.damageModifier = damageModifier;
        this.radiusModifier = radiusModifier;
    }

    public LivingEntity getTarget() {
        return target;
    }

    @Nullable
    public LivingEntity getAttacker() {
        return attacker;
    }

    @Nullable
    public ItemStack getTool() {
        return tool;
    }

    public Element getElement() {
        return element;
    }

    public float getAmount() {
        return amount;
    }

    public float applyHookMultiplier(float base) {
        return hookMultiplier.apply(base);
    }

    public float applyDamageModifier(float base) {
        return damageModifier.apply(base);
    }

    public float applyRadiusModifier(float base) {
        return radiusModifier.apply(base);
    }
}
