package cjherm.familytreeviewer.ui.media;

import cjherm.familytreeviewer.model.MediaItem;
import cjherm.familytreeviewer.texts.Texts;

import java.io.IOException;
import java.nio.file.Files;
import java.nio.file.Path;
import java.util.ArrayList;
import java.util.List;

/** The line about a media file in its window, e.g. "JPG · 1280 × 853 pixels · 433 KB". */
final class FileInfo {

    private static final long KB = 1024;
    private static final long MB = 1024 * KB;
    private static final long GB = 1024 * MB;

    private FileInfo() {
    }

    /**
     * @param file   the medium's file, asked for its size if the chronicle does not know it
     * @param width  width of the image in pixels, or 0 if not known (also for audio and video)
     * @param height height of the image in pixels
     */
    static String text(MediaItem item, Path file, int width, int height) {
        List<String> parts = new ArrayList<>();
        String type = GalleryView.fileType(item);
        if (!type.isEmpty()) {
            parts.add(type);
        }
        if (width > 0 && height > 0) {
            parts.add(Texts.get("media.pixels", String.valueOf(width), String.valueOf(height)));
        }
        long size = item.size() != null ? item.size() : sizeOf(file);
        if (size >= 0) {
            parts.add(size(size));
        }
        return String.join(" · ", parts);
    }

    /** Readable file size, e.g. "433 KB" or "2.4 MB". */
    static String size(long bytes) {
        if (bytes < MB) {
            return Math.max(1, Math.round((double) bytes / KB)) + " KB";
        }
        return bytes < GB ? String.format(Texts.locale(), "%.1f MB", (double) bytes / MB)
                : String.format(Texts.locale(), "%.1f GB", (double) bytes / GB);
    }

    private static long sizeOf(Path file) {
        try {
            return Files.size(file);
        } catch (IOException e) {
            return -1; // missing: the media page says so
        }
    }
}
