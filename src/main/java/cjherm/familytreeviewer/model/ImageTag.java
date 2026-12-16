package cjherm.familytreeviewer.model;

/**
 * Link of a person to an image, optionally at a spot in the image.
 *
 * @param personId GEDCOM identifier of the person, e.g. {@code @I3@}
 * @param x        horizontal position relative to the image width (0 = left, 1 = right),
 *                 or {@code null} if no spot is marked
 * @param y        vertical position relative to the image height (0 = top, 1 = bottom), or {@code null}
 */
public record ImageTag(String personId, Double x, Double y) {

    public ImageTag {
        if ((x == null) != (y == null)) {
            throw new IllegalArgumentException("x und y müssen beide gesetzt oder beide leer sein");
        }
        if (x != null) {
            x = clamp(x);
            y = clamp(y);
        }
    }

    /** Link without a marked spot. */
    public static ImageTag withoutPosition(String personId) {
        return new ImageTag(personId, null, null);
    }

    /** {@code true} if a spot in the image is marked. */
    public boolean isPositioned() {
        return x != null;
    }

    private static double clamp(double value) {
        return Math.max(0, Math.min(1, value));
    }
}
