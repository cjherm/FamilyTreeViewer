package cjherm.familytreeviewer.model;

/**
 * Link of a person to an image, optionally at a spot in the image.
 *
 * @param personId GEDCOM identifier of the person, e.g. {@code @I3@}
 * @param x        horizontal position relative to the image width (0 = left, 1 = right),
 *                 or {@code null} if no spot is marked
 * @param y        vertical position relative to the image height (0 = top, 1 = bottom), or {@code null}
 */
public record MediaTag(String personId, Double x, Double y) {

    public MediaTag {
        if ((x == null) != (y == null)) {
            throw new IllegalArgumentException("x and y must both be set or both be empty");
        }
        if (x != null) {
            x = clamp(x);
            y = clamp(y);
        }
    }

    /** Link without a marked spot. */
    public static MediaTag withoutPosition(String personId) {
        return new MediaTag(personId, null, null);
    }

    /** {@code true} if a spot in the image is marked. */
    public boolean isPositioned() {
        return x != null;
    }

    /** The same spot after turning the image by 90° clockwise, {@code turns} times (negative: counterclockwise). */
    public MediaTag turned(int turns) {
        if (!isPositioned()) {
            return this;
        }
        return switch (Math.floorMod(turns, 4)) {
            case 1 -> new MediaTag(personId, 1 - y, x);
            case 2 -> new MediaTag(personId, 1 - x, 1 - y);
            case 3 -> new MediaTag(personId, y, 1 - x);
            default -> this;
        };
    }

    private static double clamp(double value) {
        return Math.max(0, Math.min(1, value));
    }
}
