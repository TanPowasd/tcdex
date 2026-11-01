package org.tp.tcdex.api.chain;

import net.minecraft.server.level.ServerLevel;
import net.minecraft.world.entity.LivingEntity;
import net.minecraft.world.entity.player.Player;
import net.minecraft.world.phys.Vec3;
import org.tp.tcdex.api.element.Element;

import javax.annotation.Nullable;
import java.util.Collections;
import java.util.EnumSet;
import java.util.List;
import java.util.Objects;
import java.util.Set;
import java.util.function.Consumer;
import java.util.function.Predicate;

/**
 * 命名特化和弦配方（支持精确元素序列、包含/排除元素集、最低档位、指定和弦范式、声明式效果与自定义代码回调）。
 */
public final class SignatureChord {

    @FunctionalInterface
    public interface Handler {
        void onTrigger(Context context);
    }

    public record Context(
            ServerLevel level,
            Vec3 center,
            Player triggerPlayer,
            List<Player> recipients,
            ChordDescriptor chord,
            ChainTriggerTime triggerTime,
            @Nullable LivingEntity focusTarget
    ) {
        public Context {
            recipients = recipients == null ? List.of() : List.copyOf(recipients);
        }

        public Player player() {
            return triggerPlayer;
        }

        public ChordDescriptor descriptor() {
            return chord;
        }

        @Nullable
        public LivingEntity target() {
            return focusTarget;
        }

        public boolean coopMode() {
            return recipients.size() > 1;
        }

        public List<Element> orderedElements() {
            return chord.orderedElements();
        }

        public List<Element> distinctElements() {
            return chord.distinctElements();
        }
    }

    private final String id;
    private final String displayName;
    private final int color;
    private final int priority;
    private final int minStage;
    @Nullable
    private final ChordArchetype requiredArchetype;
    private final List<Element> exactSequence;
    private final List<Element> containsElements;
    private final List<Element> excludeElements;
    private final Set<ChainTriggerTime> triggerTimes;
    @Nullable
    private final Predicate<ChordDescriptor> customMatcher;
    @Nullable
    private final SignatureChordEffect effect;
    @Nullable
    private final Handler handler;

    private SignatureChord(Builder builder) {
        this.id = builder.id;
        this.displayName = builder.displayName == null ? "" : builder.displayName;
        this.color = builder.color;
        this.priority = builder.priority;
        this.minStage = Math.max(1, builder.minStage);
        this.requiredArchetype = builder.requiredArchetype;
        this.exactSequence = List.copyOf(builder.exactSequence);
        this.containsElements = List.copyOf(builder.containsElements);
        this.excludeElements = List.copyOf(builder.excludeElements);
        this.triggerTimes = builder.triggerTimes.isEmpty()
                ? EnumSet.of(ChainTriggerTime.CHORD_RELEASE, ChainTriggerTime.FINISHER)
                : EnumSet.copyOf(builder.triggerTimes);
        this.customMatcher = builder.customMatcher;
        this.effect = builder.effect;
        this.handler = builder.handler;
    }

    public static Builder builder(String id) {
        return new Builder(id);
    }

    public String id() {
        return id;
    }

    public String displayName() {
        return displayName;
    }

    public int color() {
        return color;
    }

    public int priority() {
        return priority;
    }

    public int minStage() {
        return minStage;
    }

    @Nullable
    public ChordArchetype requiredArchetype() {
        return requiredArchetype;
    }

    public Set<ChainTriggerTime> triggerTimes() {
        return Collections.unmodifiableSet(triggerTimes);
    }

    @Nullable
    public SignatureChordEffect effect() {
        return effect;
    }

    @Nullable
    public Handler handler() {
        return handler;
    }

    public boolean matches(@Nullable ChordDescriptor chord, @Nullable ChainTriggerTime triggerTime) {
        if (chord == null || triggerTime == null || !triggerTimes.contains(triggerTime)) {
            return false;
        }
        if (chord.stage() < minStage) {
            return false;
        }
        if (requiredArchetype != null && chord.archetype() != requiredArchetype) {
            return false;
        }
        if (!exactSequence.isEmpty() && !chord.orderedElements().equals(exactSequence)) {
            return false;
        }
        List<Element> distinct = chord.distinctElements();
        for (Element req : containsElements) {
            if (!distinct.contains(req)) {
                return false;
            }
        }
        for (Element banned : excludeElements) {
            if (distinct.contains(banned)) {
                return false;
            }
        }
        return customMatcher == null || customMatcher.test(chord);
    }

    public static final class Builder {
        private final String id;
        @Nullable
        private String displayName = "";
        private int color = 0xFFFFE08A;
        private int priority = 0;
        private int minStage = 2;
        @Nullable
        private ChordArchetype requiredArchetype;
        private List<Element> exactSequence = List.of();
        private List<Element> containsElements = List.of();
        private List<Element> excludeElements = List.of();
        private final EnumSet<ChainTriggerTime> triggerTimes = EnumSet.noneOf(ChainTriggerTime.class);
        @Nullable
        private Predicate<ChordDescriptor> customMatcher;
        @Nullable
        private SignatureChordEffect effect;
        @Nullable
        private Handler handler;

        private Builder(String id) {
            this.id = Objects.requireNonNull(id, "id");
        }

        public Builder displayName(@Nullable String displayName) {
            this.displayName = displayName;
            return this;
        }

        public Builder color(int color) {
            this.color = color;
            return this;
        }

        public Builder priority(int priority) {
            this.priority = priority;
            return this;
        }

        public Builder minStage(int minStage) {
            this.minStage = minStage;
            return this;
        }

        public Builder archetype(@Nullable ChordArchetype archetype) {
            this.requiredArchetype = archetype;
            return this;
        }

        public Builder exactSequence(@Nullable List<Element> sequence) {
            this.exactSequence = sequence == null ? List.of() : List.copyOf(sequence);
            return this;
        }

        public Builder containsElements(@Nullable List<Element> elements) {
            this.containsElements = elements == null ? List.of() : List.copyOf(elements);
            return this;
        }

        public Builder excludeElements(@Nullable List<Element> elements) {
            this.excludeElements = elements == null ? List.of() : List.copyOf(elements);
            return this;
        }

        public Builder triggers(ChainTriggerTime... times) {
            if (times != null) {
                for (ChainTriggerTime time : times) {
                    if (time != null) {
                        this.triggerTimes.add(time);
                    }
                }
            }
            return this;
        }

        public Builder matches(@Nullable Predicate<ChordDescriptor> matcher) {
            this.customMatcher = matcher;
            return this;
        }

        public Builder effect(@Nullable SignatureChordEffect effect) {
            this.effect = effect;
            return this;
        }

        public Builder handler(@Nullable Handler handler) {
            this.handler = handler;
            return this;
        }

        public Builder callback(@Nullable Consumer<Context> callback) {
            this.handler = callback == null ? null : callback::accept;
            return this;
        }

        public SignatureChord build() {
            return new SignatureChord(this);
        }
    }
}
