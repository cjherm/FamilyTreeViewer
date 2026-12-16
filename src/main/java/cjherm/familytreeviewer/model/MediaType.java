package cjherm.familytreeviewer.model;

import java.util.HashSet;
import java.util.List;
import java.util.Locale;
import java.util.Set;

/**
 * Type of a media file of the chronicle, determined from the file extension. Persons are tagged
 * at a spot on images; on audio and video they are only linked ("appears in it").
 */
public enum MediaType {
    IMAGE, AUDIO, VIDEO;

    /** Image formats (file extensions in lower case with a dot). */
    public static final Set<String> IMAGE_EXTENSIONS = Set.of(".jpg", ".jpeg", ".png", ".gif", ".bmp");
    /** Audio formats the app plays itself. */
    public static final Set<String> PLAYABLE_AUDIO = Set.of(".mp3", ".m4a", ".aac", ".wav", ".aif", ".aiff");
    /** Video formats the app plays itself (MP4 with H.264). */
    public static final Set<String> PLAYABLE_VIDEO = Set.of(".mp4", ".m4v");
    /** Other audio formats; played with the Windows default program. */
    public static final Set<String> OTHER_AUDIO = Set.of(".ogg", ".oga", ".flac", ".wma", ".opus");
    /** Other video formats; played with the Windows default program. */
    public static final Set<String> OTHER_VIDEO = Set.of(".avi", ".mkv", ".wmv", ".mov", ".webm", ".mpg",
            ".mpeg", ".3gp", ".flv");

    /** All audio formats. */
    public static final Set<String> AUDIO_EXTENSIONS = union(PLAYABLE_AUDIO, OTHER_AUDIO);
    /** All video formats. */
    public static final Set<String> VIDEO_EXTENSIONS = union(PLAYABLE_VIDEO, OTHER_VIDEO);

    /**
     * Extensions of already compressed formats; they are stored uncompressed in the archive,
     * because compressing them again hardly saves space and only slows down saving large files.
     */
    public static final Set<String> COMPRESSED_EXTENSIONS = union(Set.of(".jpg", ".jpeg", ".png", ".gif"),
            Set.of(".mp3", ".m4a", ".aac", ".ogg", ".oga", ".flac", ".wma", ".opus"),
            VIDEO_EXTENSIONS);

    /** The type of the file, or {@code null} if the extension is not a supported media format. */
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

    /** {@code true} if the app can play the audio or video file itself. */
    public static boolean isPlayableInApp(String fileName) {
        String extension = extension(fileName);
        return PLAYABLE_AUDIO.contains(extension) || PLAYABLE_VIDEO.contains(extension);
    }

    /** Extension in lower case with a dot, e.g. {@code .mp4}; empty if there is none. */
    public static String extension(String fileName) {
        int dot = fileName == null ? -1 : fileName.lastIndexOf('.');
        return dot < 0 ? "" : fileName.substring(dot).toLowerCase(Locale.ROOT);
    }

    /** All extensions, sorted (e.g. for file chooser filters). */
    public static List<String> sorted(Set<String> extensions) {
        return extensions.stream().sorted().toList();
    }

    @SafeVarargs
    private static Set<String> union(Set<String>... sets) {
        Set<String> all = new HashSet<>();
        for (Set<String> set : sets) {
            all.addAll(set);
        }
        return Set.copyOf(all);
    }
}
