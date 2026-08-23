package org.tp.tcdex.element;

import net.minecraft.core.particles.ParticleOptions;
import net.minecraft.core.particles.ParticleTypes;

import java.util.Objects;

/**
 * 动态元素身份。
 *
 * <p>用于取代 Java 枚举，作为元素注册表中的稳定标识。
 * 内置元素通过 {@link Elements} 提供常量，附属 Mod 可以注册自定义元素。</p>
 */
public final class Element {

    private final String id;
    private final ElementCategory category;

    public Element(String id, ElementCategory category) {
        if (id == null || id.isBlank()) {
            throw new IllegalArgumentException("Element id must not be empty");
        }
        this.id = id;
        this.category = category;
    }

    public String getId() {
        return id;
    }

    public ElementCategory getCategory() {
        return category;
    }

    public ElementDefinition getDefinition() {
        return ElementRegistry.get(this);
    }

    /** 元素粒子（演出/HUD 用） */
    public ParticleOptions getParticle() {
        ElementDefinition def = getDefinition();
        return def != null ? def.getParticle() : ParticleTypes.CLOUD;
    }

    /** 每击叠加的元素状态层数 */
    public float getStacksPerHit() {
        ElementDefinition def = getDefinition();
        return def != null ? def.getStacksPerHit() : 1.0f;
    }

    /** 元素状态有效时长（tick） */
    public int getStateDuration() {
        ElementDefinition def = getDefinition();
        return def != null ? def.getStateDuration() : 100;
    }

    /** 灼烧 DoT：每 tick 伤害 = 当前层数 × 系数 × 元素抗性（0 = 无 DoT） */
    public float getDoTPerStack() {
        ElementDefinition def = getDefinition();
        return def != null ? def.getDoTPerStack() : 0.0f;
    }

    /** 每次施加时附加到目标身上的元素附着量（用于元素反应） */
    public float getAuraPerHit() {
        ElementDefinition def = getDefinition();
        return def != null ? def.getAuraPerHit() : 0.0f;
    }

    /** TCDEX 元素色（ARGB，HUD/护盾/词条显示统一使用） */
    public int getColor() {
        ElementDefinition def = getDefinition();
        return def != null ? def.getColor() : 0xFFFFFFFF;
    }

    /** 是否可以通过「元素充能」获得（玩家武器随机池资格） */
    public boolean chargeable() {
        ElementDefinition def = getDefinition();
        return def != null && def.isChargeable();
    }

    public boolean isPseudo() {
        ElementDefinition def = getDefinition();
        return def != null && def.isPseudo();
    }

    public boolean isReactionParticipant() {
        ElementDefinition def = getDefinition();
        return def != null && def.isReactionParticipant();
    }

    @Override
    public boolean equals(Object o) {
        if (this == o) {
            return true;
        }
        if (!(o instanceof Element element)) {
            return false;
        }
        return id.equals(element.id);
    }

    @Override
    public int hashCode() {
        return Objects.hash(id);
    }

    @Override
    public String toString() {
        return id;
    }
}
