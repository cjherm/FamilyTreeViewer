package cjherm.familytreeviewer.windows;

import org.junit.jupiter.api.Test;
import org.junit.jupiter.api.io.TempDir;

import javax.imageio.ImageIO;
import java.awt.image.BufferedImage;
import java.io.IOException;
import java.io.InputStream;
import java.net.URL;
import java.nio.file.Files;
import java.nio.file.Path;

import static org.junit.jupiter.api.Assertions.assertArrayEquals;
import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertThrows;

/** TIFF is part of every Windows, so it stands for all formats Windows reads. */
class WindowsImagingTest {

    private static final int RED = 0xFFFF0000;
    private static final int BLUE = 0xFF0000FF;

    @TempDir
    Path dir;

    /** 40 × 20, left half red, right half blue. */
    private Path tiff() throws IOException {
        BufferedImage image = new BufferedImage(40, 20, BufferedImage.TYPE_INT_RGB);
        for (int y = 0; y < 20; y++) {
            for (int x = 0; x < 40; x++) {
                image.setRGB(x, y, x < 20 ? RED : BLUE);
            }
        }
        Path file = dir.resolve("Über die Straße #1.tif");
        ImageIO.write(image, "tiff", file.toFile());
        return file;
    }

    @Test
    void readsATiff() throws IOException {
        BufferedImage image = WindowsImaging.read(tiff(), 1000);
        assertEquals(40, image.getWidth());
        assertEquals(20, image.getHeight());
        assertEquals(RED, image.getRGB(2, 10));
        assertEquals(BLUE, image.getRGB(37, 10));
    }

    @Test
    void scalesDownToTheLongestSide() throws IOException {
        BufferedImage image = WindowsImaging.read(tiff(), 10);
        assertEquals(10, image.getWidth());
        assertEquals(5, image.getHeight());
    }

    @Test
    void addressGivesTheImageAsBmp() throws Exception {
        try (InputStream in = new URL(ImageUrl.of(tiff(), 1000)).openStream()) {
            BufferedImage image = ImageIO.read(in);
            assertEquals(40, image.getWidth());
            assertEquals(BLUE, image.getRGB(37, 10));
        }
    }

    @Test
    void addressGivesTheImageTurned() throws Exception {
        try (InputStream in = new URL(ImageUrl.of(tiff(), 1000, 1, false)).openStream()) {
            BufferedImage image = ImageIO.read(in);
            assertEquals(20, image.getWidth());
            assertEquals(40, image.getHeight());
            assertEquals(RED, image.getRGB(10, 2), "clockwise: the left side is on top");
            assertEquals(BLUE, image.getRGB(10, 37));
        }
        assertEquals(BLUE, WindowsImaging.read(tiff(), 1000, 3, true).getRGB(10, 2));
        assertEquals(BLUE, WindowsImaging.read(tiff(), 1000, 2, true).getRGB(2, 10));
    }

    @Test
    void unreadableFilesFail() throws IOException {
        Path broken = dir.resolve("kaputt.webp");
        Files.write(broken, new byte[]{1, 2, 3});
        assertThrows(IOException.class, () -> WindowsImaging.read(broken, 100));
        assertThrows(IOException.class, () -> WindowsImaging.read(dir.resolve("fehlt.tif"), 100));
    }

    @Test
    void turnsUprightByOrientation() {
        // stored pixels: a b c / d e f
        int a = 0xFF000001, b = 0xFF000002, c = 0xFF000003, d = 0xFF000004, e = 0xFF000005, f = 0xFF000006;
        int[] stored = {a, b, c, d, e, f};
        int[][] expected = {
                {a, b, c, d, e, f}, {c, b, a, f, e, d}, {f, e, d, c, b, a}, {d, e, f, a, b, c},
                {a, d, b, e, c, f}, {d, a, e, b, f, c}, {f, c, e, b, d, a}, {c, f, b, e, a, d}};
        for (int orientation = 1; orientation <= 8; orientation++) {
            BufferedImage image = WindowsImaging.upright(stored, 3, 2, orientation);
            int width = orientation >= 5 ? 2 : 3;
            assertEquals(width, image.getWidth());
            assertArrayEquals(expected[orientation - 1], image.getRGB(0, 0, width, 6 / width, null, 0, width),
                    "orientation " + orientation);
        }
    }

    @Test
    void transparentBecomesWhite() {
        assertEquals(0xFFFFFFFF, WindowsImaging.upright(new int[]{0x00123456}, 1, 1, 1).getRGB(0, 0));
    }
}
