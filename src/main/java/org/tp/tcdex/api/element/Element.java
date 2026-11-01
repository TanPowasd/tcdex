package org.tp.tcdex.api.element;

import net.minecraft.core.particles.ParticleOptions;
import net.minecraft.core.particles.ParticleTypes;

import java.util.Objects;

/**
 * 动态元素身份标识。
 *
 * <p>基于稳定的字符串 {@code id} 区分相等性，支持内置元素与附属 Mod / JSON 动态注册元素。</p>
 */
public final class Element {

    private final String id;
    private final ElementCategory category;

    public Element(String id, ElementCategory category) {
        if (id == null || id.isBlank()) {
            throw new IllegalArgumentException("Element id must not be empty");
        }
        this.id = id.trim();
        this.category = Objects.requireNonNull(category, "category");
    }

    public String id() {
        return id;
    }

    public String getId() {
        return id;
    }

    public ElementCategory category() {
        return category;
    }

    public ElementCategory getCategory() {
        ElementDefinition def = definition();
        return def != null ? def.category() : category;
    }

    public ElementDefinition definition() {
        return ElementRegistry.get(this);
    }

    public ParticleOptions particle() {
        ElementDefinition def = definition();
        return def != null ? def.particle() : ParticleTypes.CLOUD;
    }

    public float stacksPerHit() {
        ElementDefinition def = definition();
        return def != null ? def.stacksPerHit() : 1.0f;
    }

    public int stateDuration() {
        ElementDefinition def = definition();
        return def != null ? def.stateDuration() : 100;
    }

    public float doTPerStack() {
        ElementDefinition def = definition();
        return def != null ? def.doTPerStack() : 0.0f;
    }

    public float auraPerHit() {
        ElementDefinition def = definition();
        return def != null ? def.auraPerHit() : 0.0f;
    }

    public int color() {
        ElementDefinition def = definition();
        return def != null ? def.color() : 0xFFFFFFFF;
    }

    public boolean chargeable() {
        ElementDefinition def = definition();
        return def != null && def.chargeable();
    }

    public boolean isPseudo() {
        ElementDefinition def = definition();
        return def != null && def.pseudo();
    }

    public boolean isReactionParticipant() {
        ElementDefinition def = definition();
        return def != null && def.reactionParticipant();
    }

    @Override
    public boolean equals(Object o) {
        if (this == o) {
            return true;
        }
        return o instanceof Element other && id.equals(other.id);
    }

    @Override
    public int hashCode() {
        return id.hashCode();
    }

    @Override
    public String toString() {
        return id;
    }
}
