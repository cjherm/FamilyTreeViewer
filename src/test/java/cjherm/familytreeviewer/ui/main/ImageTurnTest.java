package cjherm.familytreeviewer.ui.main;

import javafx.scene.image.WritableImage;
import org.junit.jupiter.api.Test;

import static org.junit.jupiter.api.Assertions.assertEquals;

class ImageTurnTest {

    /** Full alpha: fully transparent pixels would all read as 0. */
    private static final int OPAQUE = 0xFF000000;

    /** 3 × 2 opaque picture with a different value in every pixel: {@link #OPAQUE} + 10 * x + y + 1. */
    private static WritableImage picture() {
        WritableImage image = new WritableImage(3, 2);
        for (int x = 0; x < 3; x++) {
            for (int y = 0; y < 2; y++) {
                image.getPixelWriter().setArgb(x, y, OPAQUE + 10 * x + y + 1);
            }
        }
        return image;
    }

    @Test
    void clockwiseTurnPutsTheTopRowOnTheRight() {
        WritableImage turned = ImageTurn.turn(picture(), false);
        assertEquals(2, (int) turned.getWidth());
        assertEquals(3, (int) turned.getHeight());
        // top left of the original (0,0) → top right; its top right (2,0) → bottom right
        assertEquals(OPAQUE + 1, turned.getPixelReader().getArgb(1, 0));
        assertEquals(OPAQUE + 21, turned.getPixelReader().getArgb(1, 2));
        assertEquals(OPAQUE + 2, turned.getPixelReader().getArgb(0, 0));
    }

    @Test
    void counterClockwiseTurnPutsTheTopRowOnTheLeft() {
        WritableImage turned = ImageTurn.turn(picture(), true);
        assertEquals(2, (int) turned.getWidth());
        assertEquals(3, (int) turned.getHeight());
        // top left of the original (0,0) → bottom left; its top right (2,0) → top left
        assertEquals(OPAQUE + 1, turned.getPixelReader().getArgb(0, 2));
        assertEquals(OPAQUE + 21, turned.getPixelReader().getArgb(0, 0));
        assertEquals(OPAQUE + 22, turned.getPixelReader().getArgb(1, 0));
    }
}
