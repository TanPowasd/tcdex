package org.tp.tcdex.api.element;

import net.minecraft.core.particles.ParticleTypes;

import javax.annotation.Nullable;
import java.util.ArrayList;
import java.util.Collection;
import java.util.Collections;
import java.util.List;
import java.util.Map;
import java.util.concurrent.ConcurrentHashMap;

/**
 * 动态元素身份与定义的线程安全唯一注册中心。
 */
public final class ElementRegistry {

    private static final Map<String, Element> ELEMENTS = new ConcurrentHashMap<>();
    private static final Map<Element, ElementDefinition> DEFINITIONS = new ConcurrentHashMap<>();

    static {
        registerDefaults();
    }

    private ElementRegistry() {
    }

    public static void registerIdentity(Element element) {
        if (element != null) {
            ELEMENTS.put(element.id(), element);
        }
    }

    public static Element registerNew(String id, ElementCategory category) {
        Element existing = getElement(id);
        if (existing != null) {
            return existing;
        }
        Element created = new Element(id, category);
        registerIdentity(created);
        register(ElementDefinition.builder(created, created.id(), category).build());
        return created;
    }

    public static void register(ElementDefinition definition) {
        if (definition == null) {
            return;
        }
        registerIdentity(definition.element());
        DEFINITIONS.put(definition.element(), definition);
    }

    @Nullable
    public static Element getElement(@Nullable String id) {
        return id == null || id.isEmpty() ? null : ELEMENTS.get(id);
    }

    @Nullable
    public static ElementDefinition get(@Nullable Element element) {
        return element == null ? null : DEFINITIONS.get(element);
    }

    @Nullable
    public static ElementDefinition getById(@Nullable String id) {
        return get(getElement(id));
    }

    @Nullable
    public static ElementCategory getCategory(@Nullable Element element) {
        ElementDefinition def = get(element);
        return def != null ? def.category() : (element != null ? element.category() : null);
    }

    public static Collection<Element> allElements() {
        return Collections.unmodifiableCollection(new ArrayList<>(ELEMENTS.values()));
    }

    public static Collection<ElementDefinition> allDefinitions() {
        return Collections.unmodifiableCollection(new ArrayList<>(DEFINITIONS.values()));
    }

    public static List<Element> reactionParticipants() {
        List<Element> result = new ArrayList<>();
        for (ElementDefinition def : DEFINITIONS.values()) {
            if (def.reactionParticipant() && !def.pseudo()) {
                result.add(def.element());
            }
        }
        return result;
    }

    private static void registerDefaults() {
        register(ElementDefinition.builder(Elements.SOLAR, "solar", ElementCategory.LIGHT)
                .displayName("烈日")
                .color(0xFFFF9A3C)
                .particle(ParticleTypes.FLAME)
                .stacksPerHit(25f)
                .stateDuration(100)
                .doTPerStack(0.01f)
                .auraPerHit(1.0f)
                .addKeyword("ignite")
                .counter(Elements.ARC)
                .build());
        register(ElementDefinition.builder(Elements.VOID, "void", ElementCategory.LIGHT)
                .displayName("虚空")
                .color(0xFF9B59B6)
                .particle(ParticleTypes.SCULK_SOUL)
                .stacksPerHit(1f)
                .stateDuration(100)
                .doTPerStack(0f)
                .auraPerHit(1.0f)
                .addKeyword("volatile")
                .addKeyword("weaken")
                .addKeyword("devour")
                .counter(Elements.STASIS)
                .build());
        register(ElementDefinition.builder(Elements.ARC, "arc", ElementCategory.LIGHT)
                .displayName("电能")
                .color(0xFF5CC8FF)
                .particle(ParticleTypes.ELECTRIC_SPARK)
                .stacksPerHit(1f)
                .stateDuration(100)
                .doTPerStack(0f)
                .auraPerHit(1.0f)
                .addKeyword("jolt")
                .addKeyword("blind")
                .addKeyword("amplified")
                .counter(Elements.VOID)
                .build());

        register(ElementDefinition.builder(Elements.STASIS, "stasis", ElementCategory.DARK)
                .displayName("冰影")
                .color(0xFF7FD8E6)
                .particle(ParticleTypes.SNOWFLAKE)
                .stacksPerHit(50f)
                .stateDuration(100)
                .doTPerStack(0f)
                .auraPerHit(1.0f)
                .addKeyword("shatter")
                .counter(Elements.STRAND)
                .build());
        register(ElementDefinition.builder(Elements.STRAND, "strand", ElementCategory.DARK)
                .displayName("缚丝")
                .color(0xFF8FDB6A)
                .particle(ParticleTypes.ENCHANT)
                .stacksPerHit(25f)
                .stateDuration(100)
                .doTPerStack(0f)
                .auraPerHit(1.0f)
                .addKeyword("sever")
                .addKeyword("suspend")
                .addKeyword("woven_mail")
                .counter(Elements.SINKSTAR)
                .build());
        register(ElementDefinition.builder(Elements.MOON, "moon", ElementCategory.DARK)
                .displayName("月")
                .chargeable(false)
                .color(0xFFC0C0FF)
                .particle(ParticleTypes.SCULK_SOUL)
                .stacksPerHit(10f)
                .stateDuration(100)
                .doTPerStack(0.01f)
                .auraPerHit(1.0f)
                .addKeyword("moon_mark")
                .addKeyword("purify")
                .build());

        register(ElementDefinition.builder(Elements.MISTFLOW, "mistflow", ElementCategory.NEUTRAL)
                .displayName("罡流")
                .color(0xFFA8E6CF)
                .particle(ParticleTypes.CLOUD)
                .stacksPerHit(1f)
                .stateDuration(100)
                .doTPerStack(0f)
                .auraPerHit(1.0f)
                .addKeyword("diffusion")
                .counter(Elements.SOLAR)
                .build());
        register(ElementDefinition.builder(Elements.TIDE, "tide", ElementCategory.NEUTRAL)
                .displayName("水")
                .chargeable(false)
                .color(0xFF3B9EFF)
                .particle(ParticleTypes.SPLASH)
                .stacksPerHit(1f)
                .stateDuration(100)
                .doTPerStack(0f)
                .auraPerHit(1.0f)
                .addKeyword("wet")
                .build());
        register(ElementDefinition.builder(Elements.SINKSTAR, "sinkstar", ElementCategory.NEUTRAL)
                .displayName("落星")
                .color(0xFF5B7DB1)
                .particle(ParticleTypes.END_ROD)
                .stacksPerHit(1f)
                .stateDuration(100)
                .doTPerStack(0f)
                .auraPerHit(1.0f)
                .addKeyword("gravity")
                .addKeyword("crystal")
                .counter(Elements.MISTFLOW)
                .build());

        register(ElementDefinition.builder(Elements.PRISM, "prism", ElementCategory.SPECIAL)
                .displayName("棱镜")
                .chargeable(false)
                .shieldWeight(0)
                .color(0xFFA78BFA)
                .particle(ParticleTypes.FIREWORK)
                .stacksPerHit(1f)
                .stateDuration(100)
                .doTPerStack(0f)
                .auraPerHit(1.0f)
                .addKeyword("refract")
                .reactionParticipant(true)
                .build());

        register(ElementDefinition.builder(Elements.KINETIC, "kinetic", ElementCategory.SPECIAL)
                .displayName("动能")
                .chargeable(false)
                .color(0xFFB8B8B8)
                .particle(ParticleTypes.SMOKE)
                .stacksPerHit(1f)
                .stateDuration(100)
                .doTPerStack(0f)
                .auraPerHit(0f)
                .addKeyword("kinetic_shield")
                .reactionParticipant(false)
                .pseudo(true)
                .build());
    }
}
