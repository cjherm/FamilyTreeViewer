package cjherm.familytreeviewer.ui.media;

import cjherm.familytreeviewer.chronicle.ChronicleDocument;
import cjherm.familytreeviewer.model.MediaItem;
import cjherm.familytreeviewer.model.MediaType;
import cjherm.familytreeviewer.ui.common.Browser;
import cjherm.familytreeviewer.ui.common.Pictures;
import javafx.scene.image.Image;
import javafx.scene.image.WritableImage;

import java.nio.file.Path;
import java.util.HashMap;
import java.util.Map;
import java.util.function.Consumer;

/**
 * Loads images of the chronicle; thumbnails are cached. Image files never change (unique
 * names), so the cache never needs clearing; an image shown turned is a picture of its own.
 */
final class ImageCache {

    private final ChronicleDocument document;
    private static final double PORTRAIT_SOURCE_SIZE = 1600;

    /** Longest side for thumbnails read by Windows: enough for wide pictures too. */
    private static final int THUMBNAIL_SOURCE_SIZE = 1200;

    private final Map<String, Image> thumbnails = new HashMap<>();
    private final Map<String, Image> portraitSources = new HashMap<>();
    private final VideoFrames videoFrames = new VideoFrames();

    ImageCache(ChronicleDocument document) {
        this.document = document;
    }

    /** Thumbnail with the given height; loaded in the background. */
    Image thumbnail(MediaItem image, double height) {
        return thumbnails.computeIfAbsent(key(image) + "@" + height,
                key -> new Image(url(image, THUMBNAIL_SOURCE_SIZE), 0, height, true, true, true));
    }

    /**
     * Image in medium resolution as the source for portrait crops (cached, loaded in the
     * background). High enough that small crops stay sharp too.
     */
    Image portraitSource(MediaItem image) {
        return portraitSources.computeIfAbsent(key(image),
                key -> new Image(url(image, (int) PORTRAIT_SOURCE_SIZE), PORTRAIT_SOURCE_SIZE, PORTRAIT_SOURCE_SIZE, true, true, true));
    }

    /**
     * Preview picture of a video, at most {@code width} wide (cached); {@code done} is called on the FX thread,
     * never if the video cannot be played.
     */
    void videoFrame(MediaItem video, double width, Consumer<Image> done) {
        videoFrames.frame(video.file(), document.resolveMedia(video), width,
                frame -> done.accept(turned(frame, video.quarterTurns())));
    }

    /** The picture turned by 90° clockwise, {@code turns} times (0..3). */
    static Image turned(Image image, int turns) {
        Image result = image;
        for (int i = 0; i < turns; i++) {
            int width = (int) result.getWidth();
            int height = (int) result.getHeight();
            WritableImage next = new WritableImage(height, width);
            for (int y = 0; y < height; y++) {
                for (int x = 0; x < width; x++) {
                    next.getPixelWriter().setArgb(height - 1 - y, x, result.getPixelReader().getArgb(x, y));
                }
            }
            result = next;
        }
        return result;
    }

    /** Forgets the pictures of a medium, e.g. after its missing file was found again. */
    void forget(String file) {
        thumbnails.keySet().removeIf(key -> key.startsWith(file + "@"));
        portraitSources.keySet().removeIf(key -> key.startsWith(file + "@"));
    }

    private static String key(MediaItem image) {
        return image.file() + "@" + image.quarterTurns();
    }

    /** Image in full size (not cached), completely loaded. */
    Image full(MediaItem image) {
        return new Image(url(image, Pictures.LARGE));
    }

    /** Like {@link #full}, but images read by Windows (also turned ones) load in the background: camera RAW may take seconds. */
    Image fullForViewing(MediaItem image) {
        return new Image(url(image, Pictures.LARGE),
                image.quarterTurns() != 0 || !MediaType.isShownByJavaFx(image.file()));
    }

    /** Where the image's file is. */
    Path file(MediaItem image) {
        return document.resolveMedia(image);
    }

    /** Opens the image with the Windows default program. */
    void openExternally(MediaItem image) {
        Browser.openFile(document.resolveMedia(image));
    }

    private String url(MediaItem image, int maxSide) {
        return Pictures.url(document.resolveMedia(image), maxSide, image.quarterTurns());
    }
}
