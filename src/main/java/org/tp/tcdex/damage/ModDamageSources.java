package org.tp.tcdex.damage;

import net.minecraft.core.Holder;
import net.minecraft.core.registries.Registries;
import net.minecraft.resources.ResourceKey;
import net.minecraft.resources.ResourceLocation;
import net.minecraft.world.damagesource.DamageSource;
import net.minecraft.world.damagesource.DamageType;
import net.minecraft.world.entity.LivingEntity;
import org.tp.tcdex.Tcdex;
import org.tp.tcdex.element.Element;
import org.tp.tcdex.element.Elements;

import javax.annotation.Nullable;

/**
 * TCDEX 自定义伤害类型工厂。
 *
 * <p>数据定义位于 {@code data/tcdex/damage_type/*.json}；动态元素没有对应 JSON 时
 * 由 {@link ElementDamageTypeRegistry} 生成运行时 DamageType。</p>
 *
 * <p><b>伤害分类</b>：
 * <ul>
 *   <li>{@link #element}：玩家/怪物的元素攻击，会触发元素反应；</li>
 *   <li>{@link #derivedElement}：元素系统自身派生的伤害（反应模块、关键词爆炸、
 *       连携引爆、残响引爆），带元素身份但<b>不再触发新的元素反应</b>；</li>
 *   <li>{@link #kinetic}：无元素词条的动能攻击；</li>
 *   <li>{@link #pure}：无视护甲与无敌帧的纯粹伤害；</li>
 *   <li>{@link #scorch}：DoT 专用，无视无敌帧且不参与关键词/反应结算。</li>
 * </ul></p>
 */
public final class ModDamageSources {

    /** 纯粹伤害：无视护甲/无敌帧（tag 见 data/minecraft/tags/damage_type） */
    public static final ResourceKey<DamageType> PURE_DAMAGE_TYPE = key("pure");

    /** 动能伤害：无元素词条时，武器攻击伤害标记为动能类型（命运2 动能武器） */
    public static final ResourceKey<DamageType> KINETIC_DAMAGE_TYPE = key("kinetic");

    /** 元素伤害：动能武器打上元素词条后，攻击伤害整体转化为对应元素伤害 */
    public static final ResourceKey<DamageType> SOLAR_DAMAGE_TYPE = key("solar");
    public static final ResourceKey<DamageType> ARC_DAMAGE_TYPE = key("arc");
    public static final ResourceKey<DamageType> VOID_DAMAGE_TYPE = key("void");
    public static final ResourceKey<DamageType> STASIS_DAMAGE_TYPE = key("stasis");
    public static final ResourceKey<DamageType> STRAND_DAMAGE_TYPE = key("strand");
    public static final ResourceKey<DamageType> MOON_DAMAGE_TYPE = key("moon");
    public static final ResourceKey<DamageType> SINKSTAR_DAMAGE_TYPE = key("sinkstar");
    public static final ResourceKey<DamageType> MISTFLOW_DAMAGE_TYPE = key("mistflow");
    public static final ResourceKey<DamageType> TIDE_DAMAGE_TYPE = key("tide");
    public static final ResourceKey<DamageType> PRISM_DAMAGE_TYPE = key("prism");

    /**
     * 灼烧/月蚀 DoT 伤害：带 bypasses_invulnerability tag（无视无敌帧）。
     * 保证每跳稳定结算，且不与玩家攻击互相吞无敌帧。
     */
    public static final ResourceKey<DamageType> SCORCH_DAMAGE_TYPE = key("scorch");

    private ModDamageSources() {
    }

    private static ResourceKey<DamageType> key(String name) {
        return ResourceKey.create(Registries.DAMAGE_TYPE, ResourceLocation.fromNamespaceAndPath(Tcdex.MODID, name));
    }

    // ===== 伤害源工厂 =====

    /** 构造"纯粹伤害"伤害源（以攻击者为来源） */
    public static DamageSource pure(LivingEntity attacker) {
        return vanilla(attacker, PURE_DAMAGE_TYPE);
    }

    /** 构造"动能伤害"伤害源（以攻击者为来源） */
    public static DamageSource kinetic(LivingEntity attacker) {
        return vanilla(attacker, KINETIC_DAMAGE_TYPE);
    }

    /** 构造灼烧/月蚀 DoT 伤害源（无视无敌帧；来源为实体自身） */
    public static DamageSource scorch(LivingEntity entity) {
        return vanilla(entity, SCORCH_DAMAGE_TYPE);
    }

    private static DamageSource vanilla(LivingEntity entity, ResourceKey<DamageType> type) {
        return new DamageSource(entity.level().registryAccess()
                .registryOrThrow(Registries.DAMAGE_TYPE).getHolderOrThrow(type), entity);
    }

    /**
     * 构造对应元素的伤害源（以攻击者为来源，死亡消息区分元素）。
     *
     * <p>该伤害会触发元素反应——用于「武器命中 / 怪物元素攻击」等一手伤害。</p>
     */
    public static DamageSource element(LivingEntity attacker, Element element) {
        return element(attacker, element, false);
    }

    /**
     * 构造元素系统派生伤害源（反应模块、关键词爆炸、连携引爆、残响引爆）。
     *
     * <p>带元素身份（吃抗性、算元素适应、显示正确死亡消息），但<b>不会</b>再触发
     * 新的元素反应，避免「反应伤害引发下一条反应」的隐式连锁。</p>
     */
    public static DamageSource derivedElement(LivingEntity attacker, Element element) {
        return element(attacker, element, true);
    }

    private static DamageSource element(LivingEntity attacker, Element element, boolean derived) {
        if (element == null) {
            throw new IllegalArgumentException("element must not be null");
        }
        Holder<DamageType> holder = ElementDamageTypeRegistry.holder(attacker.level().registryAccess(), element);
        return new ElementalDamageSource(holder, attacker, element, derived);
    }

    // ===== 伤害源判定 =====

    /** 判断伤害源是否为 TCDEX 元素伤害 */
    public static boolean isElementDamage(DamageSource source) {
        if (source instanceof ElementalDamageSource) {
            return true;
        }
        return source.is(SOLAR_DAMAGE_TYPE) || source.is(ARC_DAMAGE_TYPE) || source.is(VOID_DAMAGE_TYPE)
                || source.is(STASIS_DAMAGE_TYPE) || source.is(STRAND_DAMAGE_TYPE)
                || source.is(MOON_DAMAGE_TYPE)
                || source.is(SINKSTAR_DAMAGE_TYPE) || source.is(MISTFLOW_DAMAGE_TYPE)
                || source.is(TIDE_DAMAGE_TYPE) || source.is(PRISM_DAMAGE_TYPE);
    }

    /** 判断伤害源是否为 TCDEX 自定义伤害类型（元素/动能/纯粹/DoT） */
    public static boolean isTcdexDamage(DamageSource source) {
        return isElementDamage(source)
                || source.is(KINETIC_DAMAGE_TYPE)
                || source.is(PURE_DAMAGE_TYPE)
                || source.is(SCORCH_DAMAGE_TYPE);
    }

    /**
     * 是否为元素系统派生伤害（不应再触发元素反应/关键词结算）。
     *
     * <p>DoT（scorch）同样算派生：旧实现让灼烧每跳都过一遍关键词管线，
     * 于是 DoT 会被 Shatter 增伤 ×1.5、被 Sever 削减 ×0.6、甚至引爆自身 Volatile，
     * DoT 与状态系统互相干扰。</p>
     */
    public static boolean isDerivedDamage(DamageSource source) {
        return source.is(SCORCH_DAMAGE_TYPE)
                || (source instanceof ElementalDamageSource elemental && elemental.isDerived());
    }

    /**
     * 从伤害源解析对应的 TCDEX 元素；非 TCDEX 元素伤害返回 null。
     *
     * <p>注意：动能伤害（{@link #KINETIC_DAMAGE_TYPE}）同样返回 <b>null</b>——
     * 全代码库"null = 动能"的既有判定不被破坏；{@link Elements#KINETIC}
     * 仅为怪物护盾类型，不会作为伤害元素出现。</p>
     */
    @Nullable
    public static Element getElement(DamageSource source) {
        if (source instanceof ElementalDamageSource elemental) {
            return elemental.getElement();
        }
        if (source.is(SOLAR_DAMAGE_TYPE)) return Elements.SOLAR;
        if (source.is(ARC_DAMAGE_TYPE)) return Elements.ARC;
        if (source.is(VOID_DAMAGE_TYPE)) return Elements.VOID;
        if (source.is(STASIS_DAMAGE_TYPE)) return Elements.STASIS;
        if (source.is(STRAND_DAMAGE_TYPE)) return Elements.STRAND;
        if (source.is(MOON_DAMAGE_TYPE)) return Elements.MOON;
        if (source.is(SINKSTAR_DAMAGE_TYPE)) return Elements.SINKSTAR;
        if (source.is(MISTFLOW_DAMAGE_TYPE)) return Elements.MISTFLOW;
        if (source.is(TIDE_DAMAGE_TYPE)) return Elements.TIDE;
        if (source.is(PRISM_DAMAGE_TYPE)) return Elements.PRISM;
        return null;
    }
}
