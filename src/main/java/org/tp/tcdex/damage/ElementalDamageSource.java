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
 *
 * <p><b>派生伤害标记</b>（{@link #isDerived()}）：反应模块、关键词爆炸、连携引爆等
 * 「由元素系统自己产生」的伤害带上此标记。元素伤害命中会自动尝试触发元素反应
 * （{@link org.tp.tcdex.reaction.ElementReactionEvents}），若不区分派生伤害，
 * 融化产生的冰影伤害会立刻在同一目标上引发下一条冰影反应，形成玩家无法预期的
 * 连锁消耗（旧实现只靠全局递归深度 8 兜底）。</p>
 */
public final class ElementalDamageSource extends DamageSource {

    private final Element element;
    private final boolean derived;

    public ElementalDamageSource(Holder<DamageType> type, @Nullable Entity entity, Element element) {
        this(type, entity, element, false);
    }

    public ElementalDamageSource(Holder<DamageType> type, @Nullable Entity entity, Element element, boolean derived) {
        super(type, entity);
        this.element = element;
        this.derived = derived;
    }

    public ElementalDamageSource(Holder<DamageType> type, @Nullable Entity directEntity,
                                 @Nullable Entity causingEntity, Element element) {
        this(type, directEntity, causingEntity, element, false);
    }

    public ElementalDamageSource(Holder<DamageType> type, @Nullable Entity directEntity,
                                 @Nullable Entity causingEntity, Element element, boolean derived) {
        super(type, directEntity, causingEntity);
        this.element = element;
        this.derived = derived;
    }

    public Element getElement() {
        return element;
    }

    /** 是否为元素系统自身派生的伤害（不再触发新的元素反应） */
    public boolean isDerived() {
        return derived;
    }
}
