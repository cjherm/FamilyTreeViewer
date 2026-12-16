package cjherm.familytreeviewer.ui;

import cjherm.familytreeviewer.model.ChronikDocument;
import cjherm.familytreeviewer.model.ChronikImage;
import javafx.scene.image.Image;

import java.util.HashMap;
import java.util.Map;

/**
 * Loads images of the chronik; thumbnails are cached. Image files never change (unique
 * names), so the cache never needs clearing.
 */
final class ImageCache {

    private final ChronikDocument document;
    private static final double PORTRAIT_SOURCE_SIZE = 1600;

    private final Map<String, Image> thumbnails = new HashMap<>();
    private final Map<String, Image> portraitSources = new HashMap<>();

    ImageCache(ChronikDocument document) {
        this.document = document;
    }

    /** Thumbnail with the given height; loaded in the background. */
    Image thumbnail(ChronikImage image, double height) {
        return thumbnails.computeIfAbsent(image.file() + "@" + height,
                key -> new Image(uri(image), 0, height, true, true, true));
    }

    /**
     * Image in medium resolution as the source for portrait crops (cached, loaded in the
     * background). High enough that small crops stay sharp too.
     */
    Image portraitSource(ChronikImage image) {
        return portraitSources.computeIfAbsent(image.file(),
                key -> new Image(uri(image), PORTRAIT_SOURCE_SIZE, PORTRAIT_SOURCE_SIZE, true, true, true));
    }

    /** Image in full size (not cached). */
    Image full(ChronikImage image) {
        return new Image(uri(image));
    }

    private String uri(ChronikImage image) {
        return document.resolveImage(image).toUri().toString();
    }
}
