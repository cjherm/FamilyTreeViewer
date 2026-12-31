package cjherm.familytreeviewer.model;

import java.util.Comparator;
import java.util.List;
import java.util.stream.Stream;

/**
 * Link of a person to a medium: optionally at a spot in an image, or at moments of a recording or film.
 *
 * @param personId GEDCOM identifier of the person, e.g. {@code @I3@}
 * @param x        horizontal position relative to the image width (0 = left, 1 = right),
 *                 or {@code null} if no spot is marked
 * @param y        vertical position relative to the image height (0 = top, 1 = bottom), or {@code null}
 * @param moments  moments at which the person appears in audio or video, sorted, each time once
 */
public record MediaTag(String personId, Double x, Double y, List<MediaMoment> moments) {

    public MediaTag {
        if ((x == null) != (y == null)) {
            throw new IllegalArgumentException("x and y must both be set or both be empty");
        }
        if (x != null) {
            x = clamp(x);
            y = clamp(y);
        }
        moments = moments.stream().sorted(Comparator.comparingLong(MediaMoment::time)).toList();
    }

    /** Link without moments. */
    public MediaTag(String personId, Double x, Double y) {
        this(personId, x, y, List.of());
    }

    /** The times of the moments in milliseconds. */
    public List<Long> times() {
        return moments.stream().map(MediaMoment::time).toList();
    }

    /** Adds a moment; one at the same time is replaced. */
    public MediaTag withMoment(MediaMoment moment) {
        return new MediaTag(personId, x, y,
                Stream.concat(withoutTime(moment.time()).moments.stream(), Stream.of(moment)).toList());
    }

    public MediaTag withoutTime(long time) {
        return new MediaTag(personId, x, y, moments.stream().filter(m -> m.time() != time).toList());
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
        if (!moments.isEmpty()) {
            return new MediaTag(personId, x, y, moments.stream().map(m -> m.turned(turns)).toList());
        }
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
