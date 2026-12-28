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

    /** Image formats JavaFX shows itself (file extensions in lower case with a dot). */
    public static final Set<String> JAVAFX_IMAGES = Set.of(".jpg", ".jpeg", ".png", ".gif", ".bmp");
    /** Scans; read by Windows, but common enough for other genealogy programs. */
    private static final Set<String> TIFF_IMAGES = Set.of(".tif", ".tiff");
    /** Newer formats and camera RAW; read by Windows if the extension for them is installed. */
    private static final Set<String> SPECIAL_IMAGES = Set.of(".webp", ".avif", ".jxl",
            ".dng", ".cr2", ".cr3", ".crw", ".nef", ".nrw", ".arw", ".sr2", ".srf", ".raf", ".orf", ".rw2", ".pef", ".srw");
    /** Audio formats the app plays itself. */
    public static final Set<String> PLAYABLE_AUDIO = Set.of(".mp3", ".m4a", ".aac", ".wav", ".aif", ".aiff");
    /** Video formats the app plays itself (MP4 and MOV with H.264). */
    public static final Set<String> PLAYABLE_VIDEO = Set.of(".mp4", ".m4v", ".mov");
    /** Other audio formats; played with the Windows default program. */
    public static final Set<String> OTHER_AUDIO = Set.of(".ogg", ".oga", ".flac", ".wma", ".opus",
            ".amr", ".3ga", ".m4b");
    /** Other video formats; played with the Windows default program. */
    public static final Set<String> OTHER_VIDEO = Set.of(".avi", ".mkv", ".wmv", ".webm", ".mpg",
            ".mpeg", ".3gp", ".3g2", ".flv", ".mts", ".m2ts", ".ts", ".vob", ".asf", ".divx");

    /** All image formats. */
    public static final Set<String> IMAGE_EXTENSIONS = union(JAVAFX_IMAGES, TIFF_IMAGES, SPECIAL_IMAGES);
    /** All audio formats. */
    public static final Set<String> AUDIO_EXTENSIONS = union(PLAYABLE_AUDIO, OTHER_AUDIO);
    /** All video formats. */
    public static final Set<String> VIDEO_EXTENSIONS = union(PLAYABLE_VIDEO, OTHER_VIDEO);

    /**
     * Extensions of already compressed formats; they are stored uncompressed in the archive,
     * because compressing them again hardly saves space and only slows down saving large files.
     */
    public static final Set<String> COMPRESSED_EXTENSIONS = union(Set.of(".jpg", ".jpeg", ".png", ".gif", ".webp", ".avif", ".jxl"),
            Set.of(".mp3", ".m4a", ".m4b", ".aac", ".ogg", ".oga", ".flac", ".wma", ".opus", ".amr", ".3ga"),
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

    /** {@code true} if JavaFX can show the image itself, {@code false} if Windows has to read it. */
    public static boolean isShownByJavaFx(String fileName) {
        return JAVAFX_IMAGES.contains(extension(fileName));
    }

    /** {@code true} for images many other programs cannot open (WebP, AVIF, JPEG XL, camera RAW). */
    public static boolean isSpecialImage(String fileName) {
        return SPECIAL_IMAGES.contains(extension(fileName));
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
