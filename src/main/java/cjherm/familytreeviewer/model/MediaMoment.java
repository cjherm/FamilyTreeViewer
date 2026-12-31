package cjherm.familytreeviewer.model;

/**
 * A moment at which a person appears in a recording or film, in a film optionally with the spot in the picture.
 *
 * @param time milliseconds from the start
 * @param x    horizontal position relative to the width of the film as it is shown (0 = left, 1 = right), or
 *             {@code null}
 * @param y    vertical position relative to the height (0 = top, 1 = bottom), or {@code null}
 */
public record MediaMoment(long time, Double x, Double y) {

    public MediaMoment {
        time = Math.max(0, time);
        MediaTag spot = new MediaTag("", x, y); // the same rules as for a spot in an image
        x = spot.x();
        y = spot.y();
    }

    /** A moment without a spot. */
    public MediaMoment(long time) {
        this(time, null, null);
    }

    public boolean isPositioned() {
        return x != null;
    }

    /** The same spot after turning the film by 90° clockwise, {@code turns} times. */
    public MediaMoment turned(int turns) {
        MediaTag spot = new MediaTag("", x, y).turned(turns);
        return new MediaMoment(time, spot.x(), spot.y());
    }
}
