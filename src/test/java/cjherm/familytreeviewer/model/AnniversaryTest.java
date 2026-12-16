package cjherm.familytreeviewer.model;

import org.junit.jupiter.api.BeforeEach;
import org.junit.jupiter.api.Test;

import java.nio.file.Path;
import java.time.LocalDate;
import java.time.YearMonth;
import java.util.List;

import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertNull;
import static org.junit.jupiter.api.Assertions.assertTrue;

class AnniversaryTest {

    private FamilyTree tree;

    @BeforeEach
    void load() throws Exception {
        tree = FamilyTree.load(Path.of("src/test/resources/familie-mueller.ged"));
    }

    @Test
    void birthdaysOfTheMonthWithCount() {
        // Heinrich Müller: * 14 MAR 1920
        List<Anniversary> march = Anniversary.inMonth(tree.getPersons(), YearMonth.of(2026, 3));
        Anniversary heinrich = march.stream()
                .filter(a -> a.person().getId().equals("@I1@") && a.type() == Anniversary.Type.BIRTH)
                .findFirst().orElseThrow();
        assertEquals(LocalDate.of(2026, 3, 14), heinrich.date());
        assertEquals(106, heinrich.count());
    }

    @Test
    void deathDaysOfDeceasedPersons() {
        // Heinrich Müller: † 2 NOV 1995
        List<Anniversary> november = Anniversary.inMonth(tree.getPersons(), YearMonth.of(2026, 11));
        Anniversary death = november.stream()
                .filter(a -> a.type() == Anniversary.Type.DEATH && a.person().getId().equals("@I1@"))
                .findFirst().orElseThrow();
        assertEquals(LocalDate.of(2026, 11, 2), death.date());
        assertEquals(31, death.count());
    }

    @Test
    void impreciseDatesAreLeftOut() {
        // Lukas Schäfer: * ABT 1980
        for (int m = 1; m <= 12; m++) {
            assertTrue(Anniversary.inMonth(tree.getPersons(), YearMonth.of(2026, m)).stream()
                    .noneMatch(a -> a.person().getId().equals("@I9@")));
        }
    }

    @Test
    void nothingBeforeTheFirstAnniversary() {
        // Lena Müller: * 9 APR 2006
        assertTrue(Anniversary.inMonth(tree.getPersons(), YearMonth.of(2006, 4)).stream()
                .noneMatch(a -> a.person().getId().equals("@I11@")));
        assertEquals(1, Anniversary.inMonth(tree.getPersons(), YearMonth.of(2007, 4)).stream()
                .filter(a -> a.person().getId().equals("@I11@")).findFirst().orElseThrow().count());
    }

    @Test
    void sortedByDay() {
        List<Anniversary> all = Anniversary.inMonth(tree.getPersons(), YearMonth.of(2026, 12));
        for (int i = 1; i < all.size(); i++) {
            assertTrue(!all.get(i).date().isBefore(all.get(i - 1).date()));
        }
    }

    @Test
    void exactDayOnlyForFullDates() {
        assertEquals(LocalDate.of(1920, 3, 14), GedcomDate.exactDay("14 MAR 1920"));
        assertEquals(LocalDate.of(1960, 2, 29), GedcomDate.exactDay("29 FEB 1960"));
        assertNull(GedcomDate.exactDay("MAR 1920"));
        assertNull(GedcomDate.exactDay("1920"));
        assertNull(GedcomDate.exactDay("ABT 14 MAR 1920"));
        assertNull(GedcomDate.exactDay("BEF 14 MAR 1920"));
        assertNull(GedcomDate.exactDay("BET 1918 AND 1920"));
        assertNull(GedcomDate.exactDay(null));
    }
}
