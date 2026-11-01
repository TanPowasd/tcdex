package org.tp.tcdex.domain.damage;

import net.minecraft.core.Holder;
import net.minecraft.world.damagesource.DamageSource;
import net.minecraft.world.damagesource.DamageType;
import net.minecraft.world.entity.Entity;
import org.tp.tcdex.api.element.Element;

import javax.annotation.Nullable;
import java.util.Objects;

/**
 * 携带动态元素身份与「一手 / 派生」语义标记的自定义伤害源。
 */
public final class ElementalDamageSource extends DamageSource {

    private final Element element;
    private final boolean derived;

    public ElementalDamageSource(Holder<DamageType> type, @Nullable Entity entity, Element element, boolean derived) {
        super(type, entity);
        this.element = Objects.requireNonNull(element, "element");
        this.derived = derived;
    }

    public ElementalDamageSource(Holder<DamageType> type, @Nullable Entity directEntity,
                                 @Nullable Entity causingEntity, Element element, boolean derived) {
        super(type, directEntity, causingEntity);
        this.element = Objects.requireNonNull(element, "element");
        this.derived = derived;
    }

    public Element element() {
        return element;
    }

    public boolean isDerived() {
        return derived;
    }
}
