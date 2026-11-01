package org.tp.tcdex.domain.chain;

import org.tp.tcdex.api.chain.ChainNote;
import org.tp.tcdex.api.chain.ChordArchetype;
import org.tp.tcdex.api.chain.ChordDescriptor;
import org.tp.tcdex.api.element.Element;
import org.tp.tcdex.api.element.ElementCategory;
import org.tp.tcdex.api.element.ElementRegistry;
import org.tp.tcdex.api.element.Elements;
import org.tp.tcdex.core.config.ConfigSnapshot;

import javax.annotation.Nullable;
import java.util.ArrayList;
import java.util.HashSet;
import java.util.List;
import java.util.Set;
import java.util.UUID;

/**
 * 四槽有序音符谱面和弦形态纯函数解析器（无外部副作用，单人与多人共享同一音乐乐理）。
 */
public final class ChordAnalyzer {

    public static final float ALTERNATING_DUET_BONUS = 1.20f;
    public static final float HIGHLIGHT_NOTE_BONUS = 0.08f;

    private ChordAnalyzer() {
    }

    @Nullable
    public static ChordDescriptor analyze(@Nullable List<ChainNote> notes, boolean cadenzaActive) {
        if (notes == null || notes.isEmpty()) {
            return null;
        }
        int limit = Math.min(4, notes.size());
        List<ChainNote> slice = notes.subList(0, limit);

        List<Element> distinct = new ArrayList<>(4);
        boolean hasLight = false;
        boolean hasDark = false;
        boolean hasPrism = false;
        int highlightCount = 0;
        Set<UUID> contributors = new HashSet<>();

        for (ChainNote note : slice) {
            Element el = note.element();
            if (!distinct.contains(el)) {
                distinct.add(el);
            }
            if (Elements.PRISM.equals(el)) {
                hasPrism = true;
            }
            ElementCategory category = ElementRegistry.getCategory(el);
            if (category == ElementCategory.LIGHT) {
                hasLight = true;
            } else if (category == ElementCategory.DARK) {
                hasDark = true;
            }
            if (note.isHighlighted()) {
                highlightCount++;
            }
            if (note.contributorUuid() != null) {
                contributors.add(note.contributorUuid());
            }
        }

        int d = distinct.size();
        ChordArchetype archetype;
        if (d <= 1) {
            archetype = ChordArchetype.MONOCHROME_ARIA;
        } else if (d == 2) {
            archetype = ((hasLight && hasDark) || hasPrism)
                    ? ChordArchetype.TWILIGHT_ECLIPSE
                    : ChordArchetype.DUAL_DUET;
        } else if (d == 3) {
            archetype = ChordArchetype.TRIAD_SYMPHONY;
        } else {
            archetype = ChordArchetype.OMNI_FINALE;
        }

        boolean alternatingDuet = slice.size() == 4
                && d == 2
                && slice.get(0).element().equals(slice.get(2).element())
                && slice.get(1).element().equals(slice.get(3).element())
                && !slice.get(0).element().equals(slice.get(1).element());

        ConfigSnapshot.ChainSettings cfg = ConfigSnapshot.get().chain();
        int stage = slice.size();
        float stageMult = switch (stage) {
            case 1 -> 0.85f;
            case 2 -> cfg.stage2Mult();
            case 3 -> cfg.stage3Mult();
            default -> cfg.stage4Mult();
        };

        float harmonyMult = 1.0f + highlightCount * HIGHLIGHT_NOTE_BONUS;
        if (alternatingDuet) {
            harmonyMult *= ALTERNATING_DUET_BONUS;
        }
        if (cadenzaActive) {
            harmonyMult *= cfg.cadenzaBonusMult();
        }

        int distinctContributors = Math.max(1, contributors.size());
        float coopMult = distinctContributors > 1
                ? 1.0f + cfg.coopParticipantBonus() * (distinctContributors - 1)
                : 1.0f;

        Element lead = slice.get(0).element();
        Element coda = slice.get(slice.size() - 1).element();

        return new ChordDescriptor(
                archetype,
                stage,
                slice,
                distinct,
                lead,
                coda,
                alternatingDuet,
                cadenzaActive,
                highlightCount,
                distinctContributors,
                stageMult,
                harmonyMult,
                coopMult
        );
    }
}
