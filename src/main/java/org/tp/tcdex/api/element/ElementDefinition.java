package org.tp.tcdex.api.element;

import net.minecraft.core.particles.ParticleOptions;
import net.minecraft.core.particles.ParticleTypes;

import javax.annotation.Nullable;
import java.util.ArrayList;
import java.util.List;
import java.util.Objects;

/**
 * 元素的不可变战斗与表现定义。
 */
public record ElementDefinition(
        Element element,
        String id,
        ElementCategory category,
        String displayName,
        int color,
        ParticleOptions particle,
        float stacksPerHit,
        int stateDuration,
        float doTPerStack,
        float auraPerHit,
        boolean chargeable,
        int shieldWeight,
        boolean reactionParticipant,
        boolean pseudo,
        @Nullable Element counter,
        List<String> keywords
) {
    public ElementDefinition {
        Objects.requireNonNull(element, "element");
        Objects.requireNonNull(id, "id");
        Objects.requireNonNull(category, "category");
        displayName = displayName == null || displayName.isBlank() ? id : displayName;
        particle = particle != null ? particle : ParticleTypes.CLOUD;
        keywords = keywords == null ? List.of() : List.copyOf(keywords);
    }

    public static Builder builder(Element element, String id, ElementCategory category) {
        return new Builder(element, id, category);
    }

    public Builder toBuilder() {
        Builder b = new Builder(element, id, category)
                .displayName(displayName)
                .color(color)
                .particle(particle)
                .stacksPerHit(stacksPerHit)
                .stateDuration(stateDuration)
                .doTPerStack(doTPerStack)
                .auraPerHit(auraPerHit)
                .chargeable(chargeable)
                .shieldWeight(shieldWeight)
                .reactionParticipant(reactionParticipant)
                .pseudo(pseudo)
                .counter(counter);
        keywords.forEach(b::addKeyword);
        return b;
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
        private boolean chargeable = true;
        private int shieldWeight = 1;
        private boolean reactionParticipant = true;
        private boolean pseudo = false;
        @Nullable
        private Element counter;
        private final List<String> keywords = new ArrayList<>();

        private Builder(Element element, String id, ElementCategory category) {
            this.element = Objects.requireNonNull(element);
            this.id = Objects.requireNonNull(id);
            this.category = Objects.requireNonNull(category);
            this.displayName = id;
        }

        public Builder displayName(String val) { this.displayName = val; return this; }
        public Builder color(int val) { this.color = val; return this; }
        public Builder particle(ParticleOptions val) { this.particle = val; return this; }
        public Builder stacksPerHit(float val) { this.stacksPerHit = val; return this; }
        public Builder stateDuration(int val) { this.stateDuration = val; return this; }
        public Builder doTPerStack(float val) { this.doTPerStack = val; return this; }
        public Builder auraPerHit(float val) { this.auraPerHit = val; return this; }
        public Builder chargeable(boolean val) { this.chargeable = val; return this; }
        public Builder shieldWeight(int val) { this.shieldWeight = val; return this; }
        public Builder reactionParticipant(boolean val) { this.reactionParticipant = val; return this; }
        public Builder pseudo(boolean val) { this.pseudo = val; return this; }
        public Builder counter(@Nullable Element val) { this.counter = val; return this; }

        public Builder addKeyword(String keyword) {
            if (keyword != null && !keyword.isBlank() && !keywords.contains(keyword)) {
                keywords.add(keyword);
            }
            return this;
        }

        public Builder replaceKeywords(List<String> list) {
            keywords.clear();
            if (list != null) {
                list.forEach(this::addKeyword);
            }
            return this;
        }

        public ElementDefinition build() {
            return new ElementDefinition(
                    element, id, category, displayName, color, particle,
                    stacksPerHit, stateDuration, doTPerStack, auraPerHit,
                    chargeable, shieldWeight, reactionParticipant, pseudo,
                    counter, keywords
            );
        }
    }
}
