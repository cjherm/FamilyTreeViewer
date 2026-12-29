package cjherm.familytreeviewer.ui.common;

import cjherm.familytreeviewer.model.MediaType;
import cjherm.familytreeviewer.windows.ImageUrl;
import javafx.scene.image.Image;

import java.nio.file.Path;

/** The one way to load image files: formats JavaFX does not know are read by Windows. */
public final class Pictures {

    /** Longest side of images read by Windows when shown large: sharp on any screen, without filling the memory. */
    public static final int LARGE = 5000;

    private Pictures() {
    }

    /**
     * Address of the image file for {@link Image}.
     *
     * @param maxSide longest side of an image read by Windows; JavaFX's own formats are not affected
     */
    public static String url(Path file, int maxSide) {
        return MediaType.isShownByJavaFx(file.getFileName().toString()) ? file.toUri().toString()
                : ImageUrl.of(file, maxSide);
    }

    /**
     * Like {@link #url(Path, int)} for an image shown turned; a turned image is always read by Windows.
     *
     * @param quarterTurns how often to turn it by 90° clockwise (0..3)
     */
    public static String url(Path file, int maxSide, int quarterTurns) {
        // JavaFX ignores the orientation stored in a JPG, so the turned image must do the same
        return quarterTurns == 0 ? url(file, maxSide)
                : ImageUrl.of(file, maxSide, quarterTurns, !MediaType.isShownByJavaFx(file.getFileName().toString()));
    }

    /** Runs {@code action} when the image cannot be loaded, now or later (on the FX thread). */
    public static void onError(Image image, Runnable action) {
        if (image.isError()) {
            action.run();
        } else if (image.getProgress() < 1) { // a loaded image cannot fail any more
            image.errorProperty().addListener((obs, old, error) -> {
                if (error) {
                    action.run();
                }
            });
        }
    }

    /** Runs {@code action} when the image is loaded, now or later (on the FX thread); not after an error. */
    public static void onLoaded(Image image, Runnable action) {
        if (image.getProgress() >= 1) {
            if (!image.isError()) {
                action.run();
            }
        } else {
            image.progressProperty().addListener((obs, old, progress) -> {
                if (progress.doubleValue() >= 1 && !image.isError()) {
                    action.run();
                }
            });
        }
    }
}
