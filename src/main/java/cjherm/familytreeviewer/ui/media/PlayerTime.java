package cjherm.familytreeviewer.ui.media;

import javafx.util.Duration;

/**
 * Time rules of the {@link MediaPlayerWindow}, without a player so they can be tested: the time display and when
 * the player counts as being at the end.
 */
final class PlayerTime {

    /** How close to the end the position may be and still count as "at the end". */
    static final Duration END_TOLERANCE = Duration.millis(200);

    private PlayerTime() {
    }

    /** "1:05" or "1:02:05". */
    static String format(Duration duration) {
        long seconds = Math.max(0, Math.round(duration.toSeconds()));
        long h = seconds / 3600;
        long m = seconds / 60 % 60;
        long s = seconds % 60;
        return h > 0 ? String.format("%d:%02d:%02d", h, m, s) : String.format("%d:%02d", m, s);
    }

    /** "0:42 / 3:10"; "?" for an unknown total length. */
    static String display(Duration now, Duration total) {
        return format(now) + " / " + (total == null || total.isUnknown() ? "?" : format(total));
    }

    /**
     * {@code true} if {@code now} is at (or just before) the end. Playing from there starts from the beginning:
     * JavaFX reports no end of media then and stays "playing" at the end.
     */
    static boolean isAtEnd(Duration now, Duration total) {
        return total != null && !total.isUnknown() && !total.isIndefinite()
                && now.greaterThanOrEqualTo(total.subtract(END_TOLERANCE));
    }
}
