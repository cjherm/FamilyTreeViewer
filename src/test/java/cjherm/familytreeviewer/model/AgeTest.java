package cjherm.familytreeviewer.model;

import org.junit.jupiter.api.Test;
import org.junit.jupiter.params.ParameterizedTest;
import org.junit.jupiter.params.provider.CsvSource;

import java.time.LocalDate;
import java.util.Optional;
import java.util.OptionalInt;

import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertFalse;
import static org.junit.jupiter.api.Assertions.assertTrue;

class AgeTest {

    private static final LocalDate TODAY = LocalDate.of(2026, 12, 10);

    private static Age living(String birth) {
        return Age.of(birth, false, null, TODAY).orElseThrow();
    }

    private static Age dead(String birth, String death) {
        return Age.of(birth, true, death, TODAY).orElseThrow();
    }

    @Test
    void exactDatesGiveExactAge() {
        Age age = living("10 DEC 1950");
        assertEquals(Age.Kind.EXACT, age.kind());
        assertEquals(76, age.min());
        assertEquals(75, living("11 DEC 1950").min()); // birthday only tomorrow

        Age dead = dead("14 MAR 1920", "2 NOV 1995");
        assertEquals(Age.Kind.EXACT, dead.kind());
        assertEquals(75, dead.min());
        assertTrue(dead.deceased());
    }

    @Test
    void yearOnlyGivesRange() {
        Age age = dead("1920", "1995");
        assertEquals(Age.Kind.RANGE, age.kind());
        assertEquals(74, age.min());
        assertEquals(75, age.max());

        Age month = living("MAR 1950");
        assertEquals(Age.Kind.EXACT, month.kind());
        assertEquals(76, month.min());
    }

    @Test
    void approximateDateGivesEstimate() {
        Age age = dead("ABT 1920", "2 NOV 1995");
        assertEquals(Age.Kind.APPROX, age.kind());
        assertEquals(75, age.estimate());
    }

    @Test
    void beforeAndAfterGiveOpenBounds() {
        Age atLeast = dead("BEF 1920", "1995");
        assertEquals(Age.Kind.AT_LEAST, atLeast.kind());
        assertEquals(75, atLeast.min());

        Age atMost = dead("AFT 1920", "1995");
        assertEquals(Age.Kind.AT_MOST, atMost.kind());
        assertEquals(74, atMost.max());
    }

    @Test
    void betweenGivesRange() {
        Age age = dead("BET 1918 AND 1920", "1995");
        assertEquals(74, age.min());
        assertEquals(77, age.max());
    }

    @ParameterizedTest
    @CsvSource(value = {
            "NULL, false, NULL",        // no birth date
            "1920, true, NULL",          // deceased without death date
            "1900, false, NULL",         // supposedly living, 126 years
            "1990, true, 1950",          // death before birth
            "unbekannt, false, NULL"     // no year recognisable
    }, nullValues = "NULL")
    void noAgeWhenItCannotBeStated(String birth, boolean deceased, String death) {
        assertEquals(Optional.empty(), Age.of(birth, deceased, death, TODAY));
    }

    @ParameterizedTest
    @CsvSource({
            "10 DEC 1950, 0",
            "11 DEC 1950, 1",
            "24 DEC 1950, 14",
            "25 DEC 1950, -1",   // 15 days: not yet
            "9 DEC 1950, -1",    // yesterday: only next year
            "3 JAN 1951, -1",
    })
    void birthdayIsAnnouncedAtMostFourteenDaysAhead(String birth, int expected) {
        OptionalInt days = Age.daysUntilBirthday(birth, false, TODAY);
        assertEquals(expected < 0 ? OptionalInt.empty() : OptionalInt.of(expected), days);
    }

    @Test
    void birthdayAcrossNewYear() {
        assertEquals(OptionalInt.of(5), Age.daysUntilBirthday("2 JAN 1951", false, LocalDate.of(2026, 12, 28)));
    }

    @Test
    void deceasedOnlyOnTheDayBeforeAndOnTheBirthday() {
        assertEquals(OptionalInt.of(0), Age.daysUntilBirthday("10 DEC 1850", true, TODAY));
        assertEquals(OptionalInt.of(1), Age.daysUntilBirthday("11 DEC 1850", true, TODAY));
        assertFalse(Age.daysUntilBirthday("12 DEC 1920", true, TODAY).isPresent());
        assertFalse(Age.daysUntilBirthday("ABT 10 DEC 1920", true, TODAY).isPresent());
    }

    @Test
    void noBirthdayForImpreciseDates() {
        assertFalse(Age.daysUntilBirthday("DEC 1950", false, TODAY).isPresent());
        assertFalse(Age.daysUntilBirthday("ABT 12 DEC 1950", false, TODAY).isPresent());
        assertFalse(Age.daysUntilBirthday("12 DEC 1900", false, TODAY).isPresent()); // implausibly old
    }

    @Test
    void leapDayBirthdayIsCelebratedOnTheTwentyEighthInCommonYears() {
        assertEquals(OptionalInt.of(0), Age.daysUntilBirthday("29 FEB 1960", false, LocalDate.of(2027, 2, 28)));
        assertEquals(OptionalInt.of(0), Age.daysUntilBirthday("29 FEB 1960", false, LocalDate.of(2028, 2, 29)));
    }
}
