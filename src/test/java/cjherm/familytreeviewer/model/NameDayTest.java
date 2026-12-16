package cjherm.familytreeviewer.model;

import cjherm.familytreeviewer.gedcom.GedcomNode;
import org.junit.jupiter.api.BeforeEach;
import org.junit.jupiter.api.Test;

import java.nio.file.Path;
import java.time.LocalDate;
import java.time.MonthDay;
import java.time.YearMonth;
import java.util.List;

import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertFalse;
import static org.junit.jupiter.api.Assertions.assertNull;
import static org.junit.jupiter.api.Assertions.assertTrue;

class NameDayTest {

    private FamilyTree tree;
    private Person karl;

    @BeforeEach
    void load() throws Exception {
        tree = FamilyTree.load(Path.of("src/test/resources/familie-mueller.ged"));
        karl = tree.getPerson("@I3@");
    }

    @Test
    void polishCalendarCoversEveryDayOfTheYear() {
        NameDays calendar = NameDays.polish();
        long days = calendar.entries().stream().map(NameDays.Entry::day).distinct().count();
        assertEquals(366, days);
        assertTrue(calendar.daysOf("Piotr").contains(MonthDay.of(6, 29)));
        assertTrue(calendar.daysOf("Józef").contains(MonthDay.of(3, 19)));
        assertTrue(calendar.daysOf("Piotr").size() > 1, "Piotr hat mehrere Namenstage");
    }

    @Test
    void searchIgnoresCaseAndPolishLetters() {
        NameDays calendar = NameDays.polish();
        assertTrue(calendar.search("jozef").stream().anyMatch(e -> e.name().equals("Józef")));
        assertTrue(calendar.search("LUKASZ").stream().anyMatch(e -> e.name().equals("Łukasz")));
        assertTrue(calendar.search("zzzz").isEmpty());
    }

    @Test
    void nameDayIsStoredAsCustomTagAndRemovedAgain() {
        tree.updatePerson(karl, PersonData.of(karl).withNameDay(MonthDay.of(11, 4)));
        assertEquals(MonthDay.of(11, 4), karl.getNameDay());
        assertEquals("4 NOV", karl.getNode().childValue("_NAMEDAY"));

        tree.updatePerson(karl, PersonData.of(karl).withNameDay(null));
        assertNull(karl.getNameDay());
        assertTrue(karl.getNode().child("_NAMEDAY").isEmpty());
    }

    @Test
    void removeAllNameDaysIsOneUndoStep() {
        Person lena = tree.getPerson("@I11@");
        tree.updatePerson(karl, PersonData.of(karl).withNameDay(MonthDay.of(11, 4)));
        tree.updatePerson(lena, PersonData.of(lena).withNameDay(MonthDay.of(11, 10)));
        assertEquals(2, tree.countNameDays());

        assertTrue(tree.removeNameDays());
        assertEquals(0, tree.countNameDays());
        assertFalse(tree.removeNameDays(), "nichts mehr zu entfernen");

        tree.undo();
        assertEquals(MonthDay.of(11, 4), tree.getPerson("@I3@").getNameDay());
        assertEquals(MonthDay.of(11, 10), tree.getPerson("@I11@").getNameDay());
    }

    @Test
    void nameDaysAppearInTheCalendarOnlyWhenRequested() {
        tree.updatePerson(karl, PersonData.of(karl).withNameDay(MonthDay.of(2, 29)));
        YearMonth feb = YearMonth.of(2027, 2);
        assertTrue(Anniversary.inMonth(tree.getPersons(), feb).stream()
                .noneMatch(a -> a.type() == Anniversary.Type.NAME_DAY));
        List<Anniversary> withNameDays = Anniversary.inMonth(tree.getPersons(), feb, true);
        Anniversary nameDay = withNameDays.stream()
                .filter(a -> a.type() == Anniversary.Type.NAME_DAY).findFirst().orElseThrow();
        assertEquals(LocalDate.of(2027, 2, 28), nameDay.date()); // no leap year
    }

    @Test
    void dayMonthFormat() {
        assertEquals("29 JUN", GedcomDate.formatDayMonth(MonthDay.of(6, 29)));
        assertEquals(MonthDay.of(6, 29), GedcomDate.parseDayMonth("29 jun"));
        assertNull(GedcomDate.parseDayMonth("31 FEB"));
        assertNull(GedcomDate.parseDayMonth("JUN 29"));
        assertNull(GedcomDate.parseDayMonth(null));
    }

    @Test
    void unknownNameDayTextIsIgnoredButKept() {
        GedcomNode node = karl.getNode();
        node.setChildValue("_NAMEDAY", "irgendwann");
        assertNull(karl.getNameDay());
        tree.updatePerson(karl, PersonData.of(karl).withNoChildren(!karl.hasNoChildrenFlag()));
        assertEquals("irgendwann", karl.getNode().childValue("_NAMEDAY"));
    }
}
