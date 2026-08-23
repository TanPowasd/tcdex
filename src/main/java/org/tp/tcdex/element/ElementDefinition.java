package org.tp.tcdex.element;

import net.minecraft.core.particles.ParticleOptions;
import net.minecraft.core.particles.ParticleTypes;

import javax.annotation.Nullable;

import java.util.ArrayList;
import java.util.Collections;
import java.util.List;

/**
 * TCDEX 元素完整定义。
 *
 * <p>这是元素体系重构后的核心数据结构：把原来散落在 {@link Element} 和各个事件里的
 * 元素参数统一收拢到一处，并支持后续数据驱动 / Add 包注册。</p>
 */
public final class ElementDefinition {

    private final Element element;
    private final String id;
    private final String displayName;
    private final ElementCategory category;
    private final int color;
    private final ParticleOptions particle;
    private final float stacksPerHit;
    private final int stateDuration;
    private final float doTPerStack;
    private final float auraPerHit;
    private final boolean pseudo;
    private final boolean reactionParticipant;

    // ===== 重构新增的资格/关系字段（唯一事实源，Manager 层只读取） =====

    /** 是否可以通过「元素充能」获得（玩家武器随机池资格；月/水/棱镜/动能为 false） */
    private final boolean chargeable;

    /** 护盾随机权重的默认值（配置缺省该元素时的兜底；棱镜默认 0 = Boss 专属，可在配置放开） */
    private final int shieldWeightDefault;

    /** 克制本元素的元素（null = 无克制位；用于护盾破盾效率 ×3 判定） */
    @Nullable
    private final Element counterElement;

    private final List<String> keywords;

    private ElementDefinition(Builder builder) {
        this.element = builder.element;
        this.id = builder.id;
        this.displayName = builder.displayName;
        this.category = builder.category;
        this.color = builder.color;
        this.particle = builder.particle;
        this.stacksPerHit = builder.stacksPerHit;
        this.stateDuration = builder.stateDuration;
        this.doTPerStack = builder.doTPerStack;
        this.auraPerHit = builder.auraPerHit;
        this.pseudo = builder.pseudo;
        this.reactionParticipant = builder.reactionParticipant;
        this.chargeable = builder.chargeable;
        this.shieldWeightDefault = builder.shieldWeightDefault;
        this.counterElement = builder.counterElement;
        this.keywords = Collections.unmodifiableList(new ArrayList<>(builder.keywords));
    }

    public static Builder builder(Element element, String id, ElementCategory category) {
        return new Builder(element, id, category);
    }

    public Element getType() {
        return element;
    }

    public String getId() {
        return id;
    }

    public String getDisplayName() {
        return displayName;
    }

    public ElementCategory getCategory() {
        return category;
    }

    public int getColor() {
        return color;
    }

    public ParticleOptions getParticle() {
        return particle;
    }

    public float getStacksPerHit() {
        return stacksPerHit;
    }

    public int getStateDuration() {
        return stateDuration;
    }

    public float getDoTPerStack() {
        return doTPerStack;
    }

    public float getAuraPerHit() {
        return auraPerHit;
    }

    public boolean isPseudo() {
        return pseudo;
    }

    public boolean isReactionParticipant() {
        return reactionParticipant;
    }

    public List<String> getKeywords() {
        return keywords;
    }

    /** 是否可通过元素充能获得（见字段注释） */
    public boolean isChargeable() {
        return chargeable;
    }

    /** 护盾随机权重默认值（配置兜底用） */
    public int getShieldWeightDefault() {
        return shieldWeightDefault;
    }

    /** 克制本元素的元素（null = 无克制位） */
    @Nullable
    public Element getCounterElement() {
        return counterElement;
    }

    public static final class Builder {
        private final Element element;
        private final String id;
        private final ElementCategory category;
        private String displayName;
        private int color = 0xFFFFFFFF;
        private ParticleOptions particle = ParticleTypes.CLOUD;
        private float stacksPerHit = 1.0f;
        private int stateDuration = 100;
        private float doTPerStack = 0.0f;
        private float auraPerHit = 1.0f;
        private boolean pseudo = false;
        private boolean reactionParticipant = true;
        private boolean chargeable = true;
        private int shieldWeightDefault = 1;
        private Element counterElement;
        private final List<String> keywords = new ArrayList<>();

        private Builder(Element element, String id, ElementCategory category) {
            this.element = element;
            this.id = id;
            this.category = category;
            this.displayName = id;
        }

        public Builder displayName(String displayName) {
            this.displayName = displayName;
            return this;
        }

        public Builder color(int color) {
            this.color = color;
            return this;
        }

        public Builder particle(ParticleOptions particle) {
            this.particle = particle;
            return this;
        }

        public Builder stacksPerHit(float stacksPerHit) {
            this.stacksPerHit = stacksPerHit;
            return this;
        }

        public Builder stateDuration(int stateDuration) {
            this.stateDuration = stateDuration;
            return this;
        }

        public Builder doTPerStack(float doTPerStack) {
            this.doTPerStack = doTPerStack;
            return this;
        }

        public Builder auraPerHit(float auraPerHit) {
            this.auraPerHit = auraPerHit;
            return this;
        }

        public Builder pseudo(boolean pseudo) {
            this.pseudo = pseudo;
            return this;
        }

        public Builder reactionParticipant(boolean reactionParticipant) {
            this.reactionParticipant = reactionParticipant;
            return this;
        }

        /** 声明是否可通过元素充能获得（默认 true） */
        public Builder chargeable(boolean chargeable) {
            this.chargeable = chargeable;
            return this;
        }

        /** 声明护盾随机权重默认值（默认 1；Boss 专属元素设 0） */
        public Builder shieldWeight(int shieldWeightDefault) {
            this.shieldWeightDefault = shieldWeightDefault;
            return this;
        }

        /** 声明克制本元素的元素（环形克制链由此展开；null = 无克制位） */
        public Builder counter(Element counterElement) {
            this.counterElement = counterElement;
            return this;
        }

        public Builder addKeyword(String keyword) {
            this.keywords.add(keyword);
            return this;
        }

        public ElementDefinition build() {
            return new ElementDefinition(this);
        }
    }
}
