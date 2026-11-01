package org.tp.tcdex.domain.reaction;

import net.minecraft.world.entity.LivingEntity;
import net.minecraft.world.level.Level;
import org.tp.tcdex.api.element.Element;
import org.tp.tcdex.api.reaction.ElementReaction;

import javax.annotation.Nullable;
import java.util.List;

/**
 * 不可变元素反应触发上下文。
 */
public record ReactionContext(
        Level level,
        LivingEntity target,
        @Nullable LivingEntity source,
        Element aura,
        Element trigger,
        List<Element> catalysts,
        ElementReaction reaction
) {
    public ReactionContext {
        catalysts = catalysts == null ? List.of() : List.copyOf(catalysts);
    }

    @Nullable
    public Element firstCatalyst() {
        return catalysts.isEmpty() ? null : catalysts.get(0);
    }

    public ReactionContext withReaction(ElementReaction adjusted) {
        return new ReactionContext(level, target, source, aura, trigger, adjusted.catalystElements(), adjusted);
    }
}
