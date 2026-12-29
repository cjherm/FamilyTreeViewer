package cjherm.familytreeviewer.ui.export;

import cjherm.familytreeviewer.log.Log;
import cjherm.familytreeviewer.model.Portrait;
import cjherm.familytreeviewer.ui.common.Pictures;
import javafx.scene.image.Image;
import javafx.scene.image.PixelFormat;

import java.awt.Graphics2D;
import java.awt.RenderingHints;
import java.awt.image.BufferedImage;
import java.nio.file.Files;
import java.nio.file.Path;

/** Cuts a person's portrait out of its photo for printing; loads it like the app does, so the same files work. */
final class PortraitPicture {

    /** Longest side the photo is loaded with: sharp enough for small crops without filling the memory. */
    private static final double SOURCE_SIZE = 3000;
    /** 45 mm at about 300 dpi. */
    private static final int MAX_HEIGHT = 540;

    private PortraitPicture() {
    }

    /**
     * @param quarterTurns how often the photo is shown turned by 90° clockwise
     * @return the picture, or {@code null} if the photo is missing or cannot be read (then without a portrait)
     */
    static BufferedImage load(Path photo, int quarterTurns, Portrait portrait) {
        if (!Files.isRegularFile(photo)) {
            Log.warn("file", "PDF without portrait: the photo is missing");
            return null;
        }
        Image image = new Image(Pictures.url(photo, (int) SOURCE_SIZE, quarterTurns), SOURCE_SIZE, SOURCE_SIZE, true,
                true);
        if (image.isError() || image.getWidth() <= 0) {
            Log.warn("file", "PDF without portrait: the photo cannot be read");
            return null;
        }
        double[] rect = portrait.pixelRect(image.getWidth(), image.getHeight());
        int left = (int) rect[0];
        int top = (int) rect[1];
        int width = Math.max(1, Math.min((int) Math.round(rect[2]), (int) image.getWidth() - left));
        int height = Math.max(1, Math.min((int) Math.round(rect[3]), (int) image.getHeight() - top));
        int[] pixels = new int[width * height];
        image.getPixelReader().getPixels(left, top, width, height, PixelFormat.getIntArgbInstance(), pixels, 0, width);
        BufferedImage crop = new BufferedImage(width, height, BufferedImage.TYPE_INT_ARGB);
        crop.setRGB(0, 0, width, height, pixels, 0, width);

        // halve step by step (smooth), then to the final size; transparent parts become white like the paper
        while (crop.getHeight() > 2 * MAX_HEIGHT) {
            crop = scaled(crop, crop.getWidth() / 2, crop.getHeight() / 2);
        }
        int targetHeight = Math.min(MAX_HEIGHT, crop.getHeight());
        return scaled(crop, Math.max(1, (int) Math.round(targetHeight * Portrait.ASPECT)), targetHeight);
    }

    private static BufferedImage scaled(BufferedImage source, int width, int height) {
        BufferedImage result = new BufferedImage(width, height, BufferedImage.TYPE_INT_RGB);
        Graphics2D g = result.createGraphics();
        g.setRenderingHint(RenderingHints.KEY_INTERPOLATION, RenderingHints.VALUE_INTERPOLATION_BICUBIC);
        g.setColor(java.awt.Color.WHITE);
        g.fillRect(0, 0, width, height);
        g.drawImage(source, 0, 0, width, height, null);
        g.dispose();
        return result;
    }
}
