package org.tp.tcdex.damage;

import net.minecraft.core.Holder;
import net.minecraft.core.Registry;
import net.minecraft.core.registries.Registries;
import net.minecraft.resources.ResourceKey;
import net.minecraft.resources.ResourceLocation;
import net.minecraft.world.damagesource.DamageScaling;
import net.minecraft.world.damagesource.DamageType;
import org.tp.tcdex.Tcdex;
import org.tp.tcdex.element.Element;

import java.util.HashMap;
import java.util.Map;
import org.tp.tcdex.element.Elements;

/**
 * 元素伤害类型注册表。
 *
 * <p>阶段 2：把 ModDamageSources 的硬编码 switch 收敛到注册表，
 * 附属 Mod 可以为自定义/覆盖元素注册伤害类型。</p>
 */
public final class ElementDamageTypeRegistry {

    private static final Map<String, ResourceKey<DamageType>> TYPES = new HashMap<>();

    /** 运行时新元素使用的独立 DamageType 实例（不依赖 datapack JSON 注册） */
    private static final Map<String, DamageType> DYNAMIC_TYPES = new HashMap<>();

    static {
        registerBuiltin(Elements.SOLAR, "solar");
        registerBuiltin(Elements.ARC, "arc");
        registerBuiltin(Elements.VOID, "void");
        registerBuiltin(Elements.STASIS, "stasis");
        registerBuiltin(Elements.STRAND, "strand");
        registerBuiltin(Elements.MOON, "moon");
        registerBuiltin(Elements.SINKSTAR, "sinkstar");
        registerBuiltin(Elements.MISTFLOW, "mistflow");
        registerBuiltin(Elements.TIDE, "tide");
        registerBuiltin(Elements.PRISM, "prism");
        registerBuiltin(Elements.KINETIC, "kinetic");
    }

    private ElementDamageTypeRegistry() {
    }

    public static void register(Element element, ResourceKey<DamageType> key) {
        if (element != null && key != null) {
            TYPES.put(element.getId(), key);
        }
    }

    public static ResourceKey<DamageType> get(Element element) {
        return element == null ? null : TYPES.get(element.getId());
    }

    /**
     * 获取创建 DamageSource 所需的 Holder。
     * 优先使用已注册的 datapack DamageType；若不存在（运行时新元素），
     * 为每个元素创建独立 DamageType 实例（Holder.direct），不依赖数据包。
     */
    public static Holder<DamageType> holder(net.minecraft.core.RegistryAccess access, Element element) {
        if (element == null) {
            throw new IllegalArgumentException("element must not be null");
        }
        ResourceKey<DamageType> key = get(element);
        if (key != null) {
            Registry<DamageType> registry = access.registryOrThrow(Registries.DAMAGE_TYPE);
            if (registry.containsKey(key)) {
                var holder = registry.getHolder(key);
                if (holder.isPresent()) {
                    return holder.get();
                }
            }
        }
        DamageType type = DYNAMIC_TYPES.computeIfAbsent(element.getId(), id -> new DamageType(
                "tcdex.element." + id.replace(':', '.'),
                DamageScaling.WHEN_CAUSED_BY_LIVING_NON_PLAYER,
                0.1f));
        return Holder.direct(type);
    }

    private static void registerBuiltin(Element element, String id) {
        TYPES.put(element.getId(), ResourceKey.create(Registries.DAMAGE_TYPE,
                ResourceLocation.fromNamespaceAndPath(Tcdex.MODID, id)));
    }
}
