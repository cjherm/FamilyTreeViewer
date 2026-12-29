package cjherm.familytreeviewer.model;

import java.util.Objects;

/**
 * Portrait of a person: a crop in passport format (35 × 45 mm, see {@link #ASPECT})
 * of an image of the chronicle. All values are relative, so they apply regardless of the
 * image resolution.
 *
 * @param personId GEDCOM identifier of the person, e.g. {@code @I3@}
 * @param file     path of the image inside the chronicle (see {@link MediaItem#file()})
 * @param x        centre of the crop relative to the image width (0..1)
 * @param y        centre of the crop relative to the image height (0..1)
 * @param size     height of the crop relative to the largest possible height in the image ({@link #MIN_SIZE}..1)
 */
public record Portrait(String personId, String file, double x, double y, double size) {

    /** Aspect ratio width : height of a passport photo (35 × 45 mm). */
    public static final double ASPECT = 35.0 / 45.0;
    /** Smallest allowed crop (relative to the largest possible height). */
    public static final double MIN_SIZE = 0.05;

    public Portrait {
        Objects.requireNonNull(personId);
        Objects.requireNonNull(file);
        x = clamp(x, 0, 1);
        y = clamp(y, 0, 1);
        size = clamp(size, MIN_SIZE, 1);
    }

    /** Largest possible height of a passport-format crop for an image of this size. */
    public static double maxHeight(double imageWidth, double imageHeight) {
        return Math.min(imageHeight, imageWidth / ASPECT);
    }

    /**
     * Crop in pixels for an image of the given size; always lies completely inside the image.
     *
     * @return {@code {left, top, width, height}}
     */
    public double[] pixelRect(double imageWidth, double imageHeight) {
        double height = size * maxHeight(imageWidth, imageHeight);
        double width = height * ASPECT;
        double left = clamp(x * imageWidth - width / 2, 0, imageWidth - width);
        double top = clamp(y * imageHeight - height / 2, 0, imageHeight - height);
        return new double[] {left, top, width, height};
    }

    /** Portrait from a crop in pixels (counterpart of {@link #pixelRect}). */
    public static Portrait fromPixels(String personId, String file, double left, double top, double height,
                                      double imageWidth, double imageHeight) {
        double width = height * ASPECT;
        return new Portrait(personId, file, (left + width / 2) / imageWidth, (top + height / 2) / imageHeight,
                height / maxHeight(imageWidth, imageHeight));
    }

    /**
     * The crop around the same spot after turning the image by 90° clockwise, {@code turns} times (negative:
     * counterclockwise). The relative size stays, see {@link #turned(int, double, double)}.
     */
    public Portrait turned(int turns) {
        return switch (Math.floorMod(turns, 4)) {
            case 1 -> new Portrait(personId, file, 1 - y, x, size);
            case 2 -> new Portrait(personId, file, 1 - x, 1 - y, size);
            case 3 -> new Portrait(personId, file, y, 1 - x, size);
            default -> this;
        };
    }

    /**
     * Like {@link #turned(int)}, but the crop keeps its height in pixels (as far as it fits).
     *
     * @param imageWidth  width of the image before turning
     * @param imageHeight height of the image before turning
     */
    public Portrait turned(int turns, double imageWidth, double imageHeight) {
        Portrait turned = turned(turns);
        if (Math.floorMod(turns, 2) == 0) {
            return turned;
        }
        double newSize = size * maxHeight(imageWidth, imageHeight) / maxHeight(imageHeight, imageWidth);
        return new Portrait(personId, file, turned.x, turned.y, newSize);
    }

    private static double clamp(double value, double min, double max) {
        return Double.isFinite(value) ? Math.max(min, Math.min(max, value)) : min;
    }
}
