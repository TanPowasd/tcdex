package org.tp.tcdex.domain.damage;

import net.minecraft.core.Holder;
import net.minecraft.core.Registry;
import net.minecraft.core.RegistryAccess;
import net.minecraft.core.registries.Registries;
import net.minecraft.resources.ResourceKey;
import net.minecraft.world.damagesource.DamageScaling;
import net.minecraft.world.damagesource.DamageType;
import org.tp.tcdex.api.element.Element;
import org.tp.tcdex.api.element.Elements;
import org.tp.tcdex.core.TcdexConstants;

import javax.annotation.Nullable;
import java.util.Map;
import java.util.concurrent.ConcurrentHashMap;

/**
 * TCDEX 全部 13 种数据驱动伤害类型 ResourceKey 与动态元素运行时回落注册表。
 */
public final class TcdexDamageTypes {

    public static final ResourceKey<DamageType> PURE = key("pure");
    public static final ResourceKey<DamageType> KINETIC = key("kinetic");
    public static final ResourceKey<DamageType> SCORCH = key("scorch");

    public static final ResourceKey<DamageType> SOLAR = key("solar");
    public static final ResourceKey<DamageType> ARC = key("arc");
    public static final ResourceKey<DamageType> VOID = key("void");
    public static final ResourceKey<DamageType> STASIS = key("stasis");
    public static final ResourceKey<DamageType> STRAND = key("strand");
    public static final ResourceKey<DamageType> MOON = key("moon");
    public static final ResourceKey<DamageType> SINKSTAR = key("sinkstar");
    public static final ResourceKey<DamageType> MISTFLOW = key("mistflow");
    public static final ResourceKey<DamageType> TIDE = key("tide");
    public static final ResourceKey<DamageType> PRISM = key("prism");

    private static final Map<String, ResourceKey<DamageType>> ELEMENT_TO_TYPE = new ConcurrentHashMap<>();
    private static final Map<String, DamageType> DYNAMIC_FALLBACKS = new ConcurrentHashMap<>();

    static {
        registerElementDamageType(Elements.SOLAR, SOLAR);
        registerElementDamageType(Elements.ARC, ARC);
        registerElementDamageType(Elements.VOID, VOID);
        registerElementDamageType(Elements.STASIS, STASIS);
        registerElementDamageType(Elements.STRAND, STRAND);
        registerElementDamageType(Elements.MOON, MOON);
        registerElementDamageType(Elements.SINKSTAR, SINKSTAR);
        registerElementDamageType(Elements.MISTFLOW, MISTFLOW);
        registerElementDamageType(Elements.TIDE, TIDE);
        registerElementDamageType(Elements.PRISM, PRISM);
        registerElementDamageType(Elements.KINETIC, KINETIC);
    }

    private TcdexDamageTypes() {
    }

    private static ResourceKey<DamageType> key(String name) {
        return ResourceKey.create(Registries.DAMAGE_TYPE, TcdexConstants.id(name));
    }

    public static void registerElementDamageType(Element element, ResourceKey<DamageType> damageTypeKey) {
        if (element != null && damageTypeKey != null) {
            ELEMENT_TO_TYPE.put(element.id(), damageTypeKey);
        }
    }

    @Nullable
    public static ResourceKey<DamageType> getDamageTypeKey(@Nullable Element element) {
        return element == null ? null : ELEMENT_TO_TYPE.get(element.id());
    }

    public static Holder<DamageType> resolveElementHolder(RegistryAccess access, Element element) {
        ResourceKey<DamageType> key = getDamageTypeKey(element);
        if (key != null) {
            Registry<DamageType> registry = access.registryOrThrow(Registries.DAMAGE_TYPE);
            var holder = registry.getHolder(key);
            if (holder.isPresent()) {
                return holder.get();
            }
        }
        DamageType dynamic = DYNAMIC_FALLBACKS.computeIfAbsent(element.id(), id -> new DamageType(
                "tcdex.element." + id.replace(':', '.'),
                DamageScaling.WHEN_CAUSED_BY_LIVING_NON_PLAYER,
                0.1f
        ));
        return Holder.direct(dynamic);
    }
}
