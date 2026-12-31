package cjherm.familytreeviewer.ui.format;

import cjherm.familytreeviewer.model.MediaDetails;
import cjherm.familytreeviewer.model.MediaItem;

import java.util.Objects;
import java.util.stream.Collectors;
import java.util.stream.Stream;

/** Texts about a medium: when and where it was taken, and its description. */
public final class MediaFormat {

    /** Longer descriptions are cut off in tooltips. */
    private static final int MAX_TOOLTIP_NOTE = 300;

    private MediaFormat() {
    }

    /** "12.06.1946 · Ulm, Germany", or only one of them; {@code null} without both. */
    public static String dateAndPlace(MediaItem item) {
        MediaDetails details = item.details();
        return join(" · ", details.date() == null ? null : GedcomDateFormatter.format(details.date()),
                details.place());
    }

    /** Date and place in the first line, then the description; {@code null} without any of them. */
    public static String details(MediaItem item) {
        return join("\n", dateAndPlace(item), item.details().note());
    }

    /** Like {@link #details}, with a long description cut off. */
    public static String shortDetails(MediaItem item) {
        String note = item.details().note();
        if (note != null && note.length() > MAX_TOOLTIP_NOTE) {
            note = note.substring(0, MAX_TOOLTIP_NOTE).strip() + "…";
        }
        return join("\n", dateAndPlace(item), note);
    }

    private static String join(String separator, String... parts) {
        String text = Stream.of(parts).filter(Objects::nonNull).collect(Collectors.joining(separator));
        return text.isEmpty() ? null : text;
    }
}
