package cjherm.familytreeviewer.ui.calendar;

import cjherm.familytreeviewer.model.Anniversary;
import cjherm.familytreeviewer.model.FamilyTree;
import cjherm.familytreeviewer.model.Person;
import org.junit.jupiter.api.BeforeEach;
import org.junit.jupiter.api.Test;

import java.nio.file.Path;
import java.time.YearMonth;
import java.util.List;
import java.util.Set;

import static org.junit.jupiter.api.Assertions.assertEquals;

class CalendarFilterTest {

    /** In April: Lena (@I11@, living) born on the 9th, @I6@ died on the 17th. */
    private static final YearMonth APRIL = YearMonth.of(2026, 4);

    private List<Person> all;

    @BeforeEach
    void load() throws Exception {
        all = List.copyOf(FamilyTree.load(Path.of("src/test/resources/familie-mueller.ged")).getPersons());
    }

    private List<String> entries(CalendarFilter filter) {
        return filter.entries(all, APRIL).stream()
                .map(a -> a.person().getId() + " " + a.type() + " " + a.date().getDayOfMonth())
                .toList();
    }

    @Test
    void everythingOnShowsBirthAndDeathDaysByDay() {
        assertEquals(List.of("@I11@ BIRTH 9", "@I6@ DEATH 17"),
                entries(new CalendarFilter(null, true, true, true, true)));
    }

    @Test
    void kindsOfDaysCanBeSwitchedOff() {
        assertEquals(List.of("@I6@ DEATH 17"), entries(new CalendarFilter(null, true, false, true, true)));
        assertEquals(List.of("@I11@ BIRTH 9"), entries(new CalendarFilter(null, true, true, false, true)));
    }

    @Test
    void withoutDeceasedTheirBirthdaysAreHiddenToo() {
        CalendarFilter filter = new CalendarFilter(null, false, true, true, true);
        assertEquals(List.of("@I11@ BIRTH 9"), entries(filter));
        assertEquals(all.stream().filter(p -> !p.isDeceased()).toList(), filter.shown(all));
    }

    @Test
    void onlyChosenPersonsAreShownAndCounted() {
        CalendarFilter filter = new CalendarFilter(Set.of("@I6@", "@I3@", "@X99@"), true, true, true, true);
        assertEquals(List.of("@I6@ DEATH 17"), entries(filter));
        assertEquals(2, filter.chosenCount(all));
        assertEquals(all.size(), new CalendarFilter(null, true, true, true, true).chosenCount(all));
    }

    @Test
    void entriesAreAnniversariesOfTheShownPersons() {
        CalendarFilter filter = new CalendarFilter(null, true, true, true, false);
        assertEquals(Anniversary.inMonth(all, APRIL), filter.entries(all, APRIL));
    }
}
