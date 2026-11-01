package org.tp.tcdex.api.chain;

import org.tp.tcdex.api.element.Element;

import java.util.List;
import java.util.Objects;

/**
 * 当前音符乐谱（1~4 槽）的正交解析结果快照。
 */
public record ChordDescriptor(
        ChordArchetype archetype,
        int stage,
        List<ChainNote> notes,
        List<Element> distinctElements,
        Element leadElement,
        Element codaElement,
        boolean alternatingDuet,
        boolean cadenzaActive,
        int highlightCount,
        int distinctContributors,
        float stageMultiplier,
        float harmonyMultiplier,
        float coopMultiplier
) {
    public ChordDescriptor {
        Objects.requireNonNull(archetype, "archetype");
        Objects.requireNonNull(leadElement, "leadElement");
        Objects.requireNonNull(codaElement, "codaElement");
        notes = notes == null ? List.of() : List.copyOf(notes);
        distinctElements = distinctElements == null ? List.of() : List.copyOf(distinctElements);
    }

    public List<Element> orderedElements() {
        return notes.stream().map(ChainNote::element).toList();
    }

    public boolean alternating() {
        return alternatingDuet;
    }

    public boolean isChordReady() {
        return stage >= 2;
    }

    public float totalMultiplier() {
        return stageMultiplier * harmonyMultiplier * coopMultiplier;
    }
}
