package org.tp.tcdex.api.chain;

import org.tp.tcdex.api.element.Element;

import javax.annotation.Nullable;
import java.util.Objects;
import java.util.UUID;

/**
 * 有序元素音符记录（用于单人 4 槽独奏谱与多人 4 槽战团合奏谱）。
 */
public record ChainNote(
        Element element,
        NoteSource source,
        long createdTick,
        @Nullable UUID contributorUuid,
        String contributorTag
) {
    public ChainNote {
        Objects.requireNonNull(element, "element");
        source = source == null ? NoteSource.CONCERTO : source;
        contributorTag = contributorTag == null ? "" : contributorTag;
    }

    public static ChainNote solo(Element element, NoteSource source, long createdTick) {
        return new ChainNote(element, source, createdTick, null, "");
    }

    public static ChainNote coop(Element element, NoteSource source, long createdTick,
                                 @Nullable UUID contributorUuid, String contributorTag) {
        return new ChainNote(element, source, createdTick, contributorUuid,
                abbreviateTag(contributorTag));
    }

    public boolean isHighlighted() {
        return source.highlighted();
    }

    public ChainNote withRefreshedTick(long tick) {
        return new ChainNote(element, source, tick, contributorUuid, contributorTag);
    }

    public static String abbreviateTag(@Nullable String name) {
        if (name == null || name.isBlank()) {
            return "";
        }
        String trimmed = name.trim();
        return trimmed.length() <= 2 ? trimmed : trimmed.substring(0, 2);
    }
}
