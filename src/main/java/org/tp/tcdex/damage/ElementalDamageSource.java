package org.tp.tcdex.damage;

import net.minecraft.core.Holder;
import net.minecraft.world.damagesource.DamageSource;
import net.minecraft.world.damagesource.DamageType;
import net.minecraft.world.entity.Entity;
import org.tp.tcdex.element.Element;

import javax.annotation.Nullable;

/**
 * 携带动态元素身份的 TCDEX 元素伤害源。
 *
 * <p>Forge 1.20.1 的 DamageType 是数据驱动注册表，运行时新增 JSON 元素无法
 * 直接注册独立 datapack DamageType；本类通过内部字段记录元素身份，
 * 使 {@link ModDamageSources#getElement(DamageSource)} 能精确反查任意动态元素。</p>
 */
public final class ElementalDamageSource extends DamageSource {

    private final Element element;

    public ElementalDamageSource(Holder<DamageType> type, @Nullable Entity entity, Element element) {
        super(type, entity);
        this.element = element;
    }

    public ElementalDamageSource(Holder<DamageType> type, @Nullable Entity directEntity,
                                 @Nullable Entity causingEntity, Element element) {
        super(type, directEntity, causingEntity);
        this.element = element;
    }

    public Element getElement() {
        return element;
    }
}
