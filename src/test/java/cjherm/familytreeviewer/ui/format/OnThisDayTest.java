package cjherm.familytreeviewer.ui.format;

import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertFalse;
import static org.junit.jupiter.api.Assertions.assertTrue;

import cjherm.familytreeviewer.model.FamilyTree;
import cjherm.familytreeviewer.model.OnThisDay;
import cjherm.familytreeviewer.model.OnThisDay.Kind;
import java.nio.file.Files;
import java.nio.file.Path;
import java.time.LocalDate;
import java.util.List;
import org.junit.jupiter.api.Test;
import org.junit.jupiter.api.io.TempDir;

/** What happened on this day, and the (German) sentences for it. */
class OnThisDayTest {

    private static final LocalDate TODAY = LocalDate.of(2026, 12, 28);

    @TempDir
    Path dir;

    private FamilyTree tree(String records) throws Exception {
        Path file = dir.resolve("day.ged");
        Files.writeString(file, "0 HEAD\n" + records + "0 TRLR\n");
        return FamilyTree.load(file);
    }

    private static String person(int id, String name, String... lines) {
        return "0 @I" + id + "@ INDI\n1 NAME " + name + "\n" + (lines.length == 0 ? "" : String.join("\n", lines) + "\n");
    }

    private List<String> sentences(String records) throws Exception {
        return OnThisDay.on(tree(records), TODAY, true).stream().map(OnThisDayText::of).toList();
    }

    @Test
    void sentencesForPersons() throws Exception {
        assertEquals(List.of("Anna Müller wird heute 74 Jahre alt"),
                sentences(person(1, "Anna /Müller/", "1 BIRT", "2 DATE 28 DEC 1952")));
        assertEquals(List.of("Anna Müller wird heute 1 Jahr alt"),
                sentences(person(1, "Anna /Müller/", "1 BIRT", "2 DATE 28 DEC 2025")));
        assertEquals(List.of("Karl Müller wäre heute 106 Jahre alt geworden"),
                sentences(person(1, "Karl /Müller/", "1 BIRT", "2 DATE 28 DEC 1920", "1 DEAT Y")));
        assertEquals(List.of("Heute vor 140 Jahren wurde Karl Müller geboren"),
                sentences(person(1, "Karl /Müller/", "1 BIRT", "2 DATE 28 DEC 1886")), "no birthday at 140");
        assertEquals(List.of("Heute vor 1 Jahr starb Karl Müller"),
                sentences(person(1, "Karl /Müller/", "1 DEAT", "2 DATE 28 DEC 2025")));
        assertEquals(List.of("Heute vor 10 Jahren wurde Eva Müller getauft",
                        "Heute vor 1 Jahr feierte Eva Müller Erstkommunion"),
                sentences(person(1, "Eva /Müller/", "1 BAPM", "2 DATE 28 DEC 2016", "1 FCOM", "2 DATE 28 DEC 2025")));
    }

    @Test
    void sentencesForCouples() throws Exception {
        String couple = person(1, "Karl /Müller/") + person(2, "Anna /Müller/") + person(3, "Ida /Berg/");
        assertEquals(List.of("Heute vor 80 Jahren heirateten Karl und Anna Müller"),
                sentences(couple + "0 @F1@ FAM\n1 HUSB @I1@\n1 WIFE @I2@\n1 MARR\n2 DATE 28 DEC 1946\n"));
        assertEquals(List.of("Heute vor 81 Jahren verlobten sich Karl Müller und Ida Berg"),
                sentences(couple + "0 @F1@ FAM\n1 HUSB @I1@\n1 WIFE @I3@\n1 ENGA\n2 DATE 28 DEC 1945\n"));
        assertEquals(List.of("Heute vor 80 Jahren heiratete Ida Berg"),
                sentences(couple + "0 @F1@ FAM\n1 WIFE @I3@\n1 MARR\n2 DATE 28 DEC 1946\n"));
        assertEquals(List.of(), sentences(couple
                + "0 @F1@ FAM\n1 HUSB @I1@\n1 WIFE @I2@\n1 MARR\n2 DATE 28 DEC 1946\n1 DIV Y\n"), "divorced");
    }

    @Test
    void onlyDatesKnownToTheDayAndInEarlierYearsCount() throws Exception {
        assertEquals(List.of(), sentences(person(1, "A /B/", "1 BIRT", "2 DATE DEC 1950")
                + person(2, "C /D/", "1 BIRT", "2 DATE ABT 28 DEC 1950") + person(3, "E /F/", "1 BIRT", "2 DATE 1950")
                + person(4, "G /H/", "1 BIRT", "2 DATE 28 DEC 2026") + person(5, "I /J/", "1 BIRT", "2 DATE 27 DEC 1950")));
    }

    @Test
    void nameDaysOnlyIfSwitchedOn() throws Exception {
        FamilyTree tree = tree(person(1, "Eva /Müller/", "1 _NAMEDAY 28 DEC"));
        assertEquals(List.of("Eva Müller hat heute Namenstag"),
                OnThisDay.on(tree, TODAY, true).stream().map(OnThisDayText::of).toList());
        assertEquals(List.of(), OnThisDay.on(tree, TODAY, false));
    }

    @Test
    void leapDayFallsOnTheTwentyEighthInCommonYears() throws Exception {
        FamilyTree tree = tree(person(1, "Eva /Müller/", "1 BIRT", "2 DATE 29 FEB 1980"));
        assertEquals(1, OnThisDay.on(tree, LocalDate.of(2026, 2, 28), true).size());
        assertEquals(0, OnThisDay.on(tree, LocalDate.of(2028, 2, 28), true).size());
        assertEquals(1, OnThisDay.on(tree, LocalDate.of(2028, 2, 29), true).size());
    }

    @Test
    void roundAnniversariesComeFirst() throws Exception {
        List<OnThisDay> entries = OnThisDay.on(tree(person(1, "Eva /Müller/", "1 BIRT", "2 DATE 28 DEC 1980")
                + person(2, "Karl /Müller/", "1 DEAT", "2 DATE 28 DEC 1976")), TODAY, true);
        assertEquals(List.of(Kind.DEATH, Kind.BIRTHDAY), entries.stream().map(OnThisDay::kind).toList());
        assertTrue(entries.get(0).isRound());
        assertFalse(entries.get(1).isRound());
    }
}
