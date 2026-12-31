package cjherm.familytreeviewer.ui.media;

import javafx.util.Duration;
import org.junit.jupiter.api.Test;

import static org.junit.jupiter.api.Assertions.assertArrayEquals;
import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertFalse;
import static org.junit.jupiter.api.Assertions.assertTrue;

class PlayerTimeTest {

    @Test
    void namesThatWouldOverlapGoIntoTheNextRow() {
        assertArrayEquals(new int[]{0, 1, 2, 0, 1}, PersonTimeline.rows(new double[]{0, 10, 20, 60, 70},
                new double[]{50, 50, 50, 50, 50}));
        assertArrayEquals(new int[]{0, 0}, PersonTimeline.rows(new double[]{0, 60}, new double[]{50, 50}));
    }

    @Test
    void formatsMinutesAndHours() {
        assertEquals("0:00", PlayerTime.format(Duration.ZERO));
        assertEquals("1:05", PlayerTime.format(Duration.seconds(65)));
        assertEquals("1:02:05", PlayerTime.format(Duration.seconds(3725)));
        assertEquals("0:00", PlayerTime.format(Duration.seconds(-3)));
    }

    @Test
    void showsAQuestionMarkForAnUnknownLength() {
        assertEquals("0:42 / 3:10", PlayerTime.display(Duration.seconds(42), Duration.seconds(190)));
        assertEquals("0:42 / ?", PlayerTime.display(Duration.seconds(42), Duration.UNKNOWN));
        assertEquals("0:42 / ?", PlayerTime.display(Duration.seconds(42), null));
    }

    /** Playing again after the end must start from the beginning (bug fixed in 3113820). */
    @Test
    void isAtTheEndOnlyCloseToTheEnd() {
        Duration total = Duration.seconds(190);
        assertTrue(PlayerTime.isAtEnd(total, total));
        assertTrue(PlayerTime.isAtEnd(Duration.seconds(189.9), total));
        assertFalse(PlayerTime.isAtEnd(Duration.seconds(189), total));
        assertFalse(PlayerTime.isAtEnd(Duration.ZERO, total));
    }

    @Test
    void isNeverAtTheEndOfAnUnknownLength() {
        assertFalse(PlayerTime.isAtEnd(Duration.seconds(10), Duration.UNKNOWN));
        assertFalse(PlayerTime.isAtEnd(Duration.seconds(10), Duration.INDEFINITE));
        assertFalse(PlayerTime.isAtEnd(Duration.seconds(10), null));
    }
}
