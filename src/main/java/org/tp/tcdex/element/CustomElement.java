package org.tp.tcdex.element;

import net.minecraft.core.particles.ParticleOptions;
import net.minecraft.core.particles.ParticleTypes;
import net.minecraft.resources.ResourceKey;
import net.minecraft.world.damagesource.DamageType;

import javax.annotation.Nullable;
import java.util.ArrayList;
import java.util.Collections;
import java.util.List;

/**
 * 自定义元素完整包。
 *
 * <p>附属 Mod 可以通过一个 API 调用同时覆盖：
 * 元素定义（数值/外观/分类/克制/关键词）+ 行为包 + 效果处理器 +
 * 关键词处理器 + 破绽效果 + 爆发效果 + 伤害类型。</p>
 */
public final class CustomElement {

    private final Element type;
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
    private final boolean chargeable;
    private final int shieldWeightDefault;
    @Nullable
    private final Element counterElement;
    private final List<String> keywords;
    @Nullable
    private final ElementBehavior behavior;
    @Nullable
    private final ElementEffectProcessor processor;
    @Nullable
    private final ElementKeywordHandler keywordHandler;
    @Nullable
    private final ElementBreakEffect breakEffect;
    @Nullable
    private final ElementBurstEffect burstEffect;
    @Nullable
    private final ResourceKey<DamageType> damageType;

    private CustomElement(Builder builder) {
        this.type = builder.type;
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
        this.behavior = builder.behavior;
        this.processor = builder.processor;
        this.keywordHandler = builder.keywordHandler;
        this.breakEffect = builder.breakEffect;
        this.burstEffect = builder.burstEffect;
        this.damageType = builder.damageType;
    }

    public static Builder builder(Element type, String id, ElementCategory category) {
        return new Builder(type, id, category);
    }

    public Element getType() {
        return type;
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

    public boolean isChargeable() {
        return chargeable;
    }

    public int getShieldWeightDefault() {
        return shieldWeightDefault;
    }

    @Nullable
    public Element getCounterElement() {
        return counterElement;
    }

    public List<String> getKeywords() {
        return keywords;
    }

    @Nullable
    public ElementBehavior getBehavior() {
        return behavior;
    }

    @Nullable
    public ElementEffectProcessor getProcessor() {
        return processor;
    }

    @Nullable
    public ElementKeywordHandler getKeywordHandler() {
        return keywordHandler;
    }

    @Nullable
    public ElementBreakEffect getBreakEffect() {
        return breakEffect;
    }

    @Nullable
    public ElementBurstEffect getBurstEffect() {
        return burstEffect;
    }

    @Nullable
    public ResourceKey<DamageType> getDamageType() {
        return damageType;
    }

    /** 转换成可注册的 ElementDefinition */
    public ElementDefinition toDefinition() {
        ElementDefinition.Builder builder = ElementDefinition.builder(type, id, category)
                .displayName(displayName)
                .color(color)
                .particle(particle)
                .stacksPerHit(stacksPerHit)
                .stateDuration(stateDuration)
                .doTPerStack(dotPerStack())
                .auraPerHit(auraPerHit)
                .pseudo(pseudo)
                .reactionParticipant(reactionParticipant)
                .chargeable(chargeable)
                .shieldWeight(shieldWeightDefault);
        if (counterElement != null) {
            builder.counter(counterElement);
        }
        for (String keyword : keywords) {
            builder.addKeyword(keyword);
        }
        return builder.build();
    }

    private float dotPerStack() {
        return doTPerStack;
    }

    public static final class Builder {
        private final Element type;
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
        private ElementBehavior behavior;
        private ElementEffectProcessor processor;
        private ElementKeywordHandler keywordHandler;
        private ElementBreakEffect breakEffect;
        private ElementBurstEffect burstEffect;
        private ResourceKey<DamageType> damageType;

        private Builder(Element type, String id, ElementCategory category) {
            this.type = type;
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

        public Builder chargeable(boolean chargeable) {
            this.chargeable = chargeable;
            return this;
        }

        public Builder shieldWeight(int shieldWeightDefault) {
            this.shieldWeightDefault = shieldWeightDefault;
            return this;
        }

        public Builder counter(@Nullable Element counterElement) {
            this.counterElement = counterElement;
            return this;
        }

        public Builder addKeyword(String keyword) {
            this.keywords.add(keyword);
            return this;
        }

        public Builder behavior(@Nullable ElementBehavior behavior) {
            this.behavior = behavior;
            return this;
        }

        public Builder processor(@Nullable ElementEffectProcessor processor) {
            this.processor = processor;
            return this;
        }

        public Builder keywordHandler(@Nullable ElementKeywordHandler keywordHandler) {
            this.keywordHandler = keywordHandler;
            return this;
        }

        public Builder breakEffect(@Nullable ElementBreakEffect breakEffect) {
            this.breakEffect = breakEffect;
            return this;
        }

        public Builder burstEffect(@Nullable ElementBurstEffect burstEffect) {
            this.burstEffect = burstEffect;
            return this;
        }

        public Builder damageType(@Nullable ResourceKey<DamageType> damageType) {
            this.damageType = damageType;
            return this;
        }

        public CustomElement build() {
            return new CustomElement(this);
        }
    }
}
