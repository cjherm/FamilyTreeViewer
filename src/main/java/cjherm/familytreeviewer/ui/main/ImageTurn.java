package cjherm.familytreeviewer.ui.main;

import javafx.scene.image.Image;
import javafx.scene.image.PixelReader;
import javafx.scene.image.PixelWriter;
import javafx.scene.image.WritableImage;

/** Turning a picture by 90° without resampling, for the vertical text of {@link BookmarkButton}. */
final class ImageTurn {

    private ImageTurn() {
    }

    /**
     * The picture turned by 90°, pixel by pixel (nothing is resampled): counter-clockwise for the left edge,
     * clockwise for the right one.
     */
    static WritableImage turn(Image image, boolean counterClockwise) {
        int width = (int) image.getWidth();
        int height = (int) image.getHeight();
        PixelReader in = image.getPixelReader();
        WritableImage turned = new WritableImage(height, width);
        PixelWriter out = turned.getPixelWriter();
        for (int y = 0; y < width; y++) {
            for (int x = 0; x < height; x++) {
                int argb = counterClockwise ? in.getArgb(width - 1 - y, x) : in.getArgb(y, height - 1 - x);
                out.setArgb(x, y, argb);
            }
        }
        return turned;
    }
}
