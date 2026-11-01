package org.tp.tcdex.domain.damage;

import net.minecraft.core.Holder;
import net.minecraft.core.registries.Registries;
import net.minecraft.resources.ResourceKey;
import net.minecraft.world.damagesource.DamageSource;
import net.minecraft.world.damagesource.DamageType;
import net.minecraft.world.entity.LivingEntity;
import org.tp.tcdex.api.element.Element;
import org.tp.tcdex.api.element.Elements;

import javax.annotation.Nullable;

/**
 * TCDEX 伤害源构造工厂与语义分类判定器。
 */
public final class TcdexDamageSources {

    private TcdexDamageSources() {
    }

    public static DamageSource pure(LivingEntity attacker) {
        return fromKey(attacker, TcdexDamageTypes.PURE);
    }

    public static DamageSource kinetic(LivingEntity attacker) {
        return fromKey(attacker, TcdexDamageTypes.KINETIC);
    }

    public static DamageSource scorch(LivingEntity entity) {
        return fromKey(entity, TcdexDamageTypes.SCORCH);
    }

    public static DamageSource element(LivingEntity attacker, Element element) {
        return createElementSource(attacker, element, false);
    }

    public static DamageSource derivedElement(LivingEntity attacker, Element element) {
        return createElementSource(attacker, element, true);
    }

    private static DamageSource createElementSource(LivingEntity attacker, Element element, boolean derived) {
        if (element == null) {
            throw new IllegalArgumentException("element must not be null");
        }
        Holder<DamageType> holder = TcdexDamageTypes.resolveElementHolder(attacker.level().registryAccess(), element);
        return new ElementalDamageSource(holder, attacker, element, derived);
    }

    private static DamageSource fromKey(LivingEntity entity, ResourceKey<DamageType> key) {
        Holder<DamageType> holder = entity.level().registryAccess()
                .registryOrThrow(Registries.DAMAGE_TYPE)
                .getHolderOrThrow(key);
        return new DamageSource(holder, entity);
    }

    public static boolean isElementDamage(DamageSource source) {
        if (source instanceof ElementalDamageSource) {
            return true;
        }
        return source.is(TcdexDamageTypes.SOLAR)
                || source.is(TcdexDamageTypes.ARC)
                || source.is(TcdexDamageTypes.VOID)
                || source.is(TcdexDamageTypes.STASIS)
                || source.is(TcdexDamageTypes.STRAND)
                || source.is(TcdexDamageTypes.MOON)
                || source.is(TcdexDamageTypes.SINKSTAR)
                || source.is(TcdexDamageTypes.MISTFLOW)
                || source.is(TcdexDamageTypes.TIDE)
                || source.is(TcdexDamageTypes.PRISM);
    }

    public static boolean isTcdexDamage(DamageSource source) {
        return isElementDamage(source)
                || source.is(TcdexDamageTypes.KINETIC)
                || source.is(TcdexDamageTypes.PURE)
                || source.is(TcdexDamageTypes.SCORCH);
    }

    /**
     * 是否为元素系统内部派生伤害（反应伤害、关键词爆炸、连携引爆、残响引爆、灼烧/月蚀 DoT）。
     * 派生伤害绝不再触发新的元素反应、关键词结算、护盾重置或元素适应。
     */
    public static boolean isDerivedDamage(DamageSource source) {
        return source.is(TcdexDamageTypes.SCORCH)
                || (source instanceof ElementalDamageSource elemental && elemental.isDerived());
    }

    @Nullable
    public static Element getElement(DamageSource source) {
        if (source instanceof ElementalDamageSource elemental) {
            return Elements.KINETIC.equals(elemental.element()) ? null : elemental.element();
        }
        if (source.is(TcdexDamageTypes.SOLAR)) return Elements.SOLAR;
        if (source.is(TcdexDamageTypes.ARC)) return Elements.ARC;
        if (source.is(TcdexDamageTypes.VOID)) return Elements.VOID;
        if (source.is(TcdexDamageTypes.STASIS)) return Elements.STASIS;
        if (source.is(TcdexDamageTypes.STRAND)) return Elements.STRAND;
        if (source.is(TcdexDamageTypes.MOON)) return Elements.MOON;
        if (source.is(TcdexDamageTypes.SINKSTAR)) return Elements.SINKSTAR;
        if (source.is(TcdexDamageTypes.MISTFLOW)) return Elements.MISTFLOW;
        if (source.is(TcdexDamageTypes.TIDE)) return Elements.TIDE;
        if (source.is(TcdexDamageTypes.PRISM)) return Elements.PRISM;
        return null;
    }
}
