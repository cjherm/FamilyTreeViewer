package de.familytreeviewer.model;

import java.util.List;
import java.util.Locale;
import java.util.Set;
import java.util.stream.Stream;

/**
 * Art einer Mediendatei der Chronik, bestimmt über die Dateiendung. Personen werden auf Bildern
 * an einer Stelle markiert; bei Audio und Video nur verknüpft („kommt vor“).
 */
public enum MediaType {
    IMAGE, AUDIO, VIDEO;

    /** Bildformate (Dateiendungen in Kleinbuchstaben mit Punkt). */
    public static final Set<String> IMAGE_EXTENSIONS = Set.of(".jpg", ".jpeg", ".png", ".gif", ".bmp");
    /** Audioformate, die die App selbst abspielt. */
    public static final Set<String> PLAYABLE_AUDIO = Set.of(".mp3", ".m4a", ".aac", ".wav", ".aif", ".aiff");
    /** Videoformate, die die App selbst abspielt (MP4 mit H.264). */
    public static final Set<String> PLAYABLE_VIDEO = Set.of(".mp4", ".m4v");
    /** Weitere Audioformate; abgespielt mit dem Standardprogramm von Windows. */
    public static final Set<String> OTHER_AUDIO = Set.of(".ogg", ".oga", ".flac", ".wma", ".opus");
    /** Weitere Videoformate; abgespielt mit dem Standardprogramm von Windows. */
    public static final Set<String> OTHER_VIDEO = Set.of(".avi", ".mkv", ".wmv", ".mov", ".webm", ".mpg",
            ".mpeg", ".3gp", ".flv");

    /** Alle Audioformate. */
    public static final Set<String> AUDIO_EXTENSIONS = union(PLAYABLE_AUDIO, OTHER_AUDIO);
    /** Alle Videoformate. */
    public static final Set<String> VIDEO_EXTENSIONS = union(PLAYABLE_VIDEO, OTHER_VIDEO);

    /**
     * Endungen bereits komprimierter Formate; sie werden unkomprimiert ins Archiv gepackt, weil
     * erneutes Komprimieren kaum Platz spart und das Speichern großer Dateien nur verlangsamt.
     */
    public static final Set<String> COMPRESSED_EXTENSIONS = union(Set.of(".jpg", ".jpeg", ".png", ".gif"),
            Set.of(".mp3", ".m4a", ".aac", ".ogg", ".oga", ".flac", ".wma", ".opus"),
            VIDEO_EXTENSIONS);

    /** Die Art der Datei, oder {@code null}, wenn die Endung kein unterstütztes Medienformat ist. */
    public static MediaType of(String fileName) {
        String extension = extension(fileName);
        if (IMAGE_EXTENSIONS.contains(extension)) {
            return IMAGE;
        }
        if (AUDIO_EXTENSIONS.contains(extension)) {
            return AUDIO;
        }
        if (VIDEO_EXTENSIONS.contains(extension)) {
            return VIDEO;
        }
        return null;
    }

    /** {@code true}, wenn die App die Audio- bzw. Videodatei selbst abspielen kann. */
    public static boolean isPlayableInApp(String fileName) {
        String extension = extension(fileName);
        return PLAYABLE_AUDIO.contains(extension) || PLAYABLE_VIDEO.contains(extension);
    }

    /** Endung in Kleinbuchstaben mit Punkt, z. B. {@code .mp4}; leer, wenn keine. */
    public static String extension(String fileName) {
        int dot = fileName == null ? -1 : fileName.lastIndexOf('.');
        return dot < 0 ? "" : fileName.substring(dot).toLowerCase(Locale.ROOT);
    }

    /** Alle Endungen, sortiert (z. B. für Dateiauswahl-Filter). */
    public static List<String> sorted(Set<String> extensions) {
        return extensions.stream().sorted().toList();
    }

    @SafeVarargs
    private static Set<String> union(Set<String>... sets) {
        return Set.copyOf(Stream.of(sets).flatMap(Set::stream).toList());
    }
}
