package cjherm.familytreeviewer.model;

import cjherm.familytreeviewer.TestData;
import org.junit.jupiter.api.BeforeAll;
import org.junit.jupiter.api.Test;

import java.util.List;

import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertFalse;
import static org.junit.jupiter.api.Assertions.assertNull;
import static org.junit.jupiter.api.Assertions.assertSame;
import static org.junit.jupiter.api.Assertions.assertTrue;

class FamilyTreeTest {

    private static FamilyTree tree;

    @BeforeAll
    static void load() throws Exception {
        tree = TestData.sampleTree();
    }

    /** Coordinates go into every event at that place, as one undo step. */
    @Test
    void setsPlaceCoordinatesAsOneUndoStep() throws Exception {
        FamilyTree t = TestData.sampleTree();
        String stuttgart = "Stuttgart, Baden-Württemberg, Deutschland";
        Person heinrich = t.getPerson("@I1@");
        assertFalse(heinrich.getBirth().hasCoordinates());

        assertTrue(t.setPlaceCoordinates(stuttgart, 48.77585, -9.18293));
        Event birth = t.getPerson("@I1@").getBirth();
        assertEquals(48.77585, birth.latitude(), 1e-9);
        assertEquals(-9.18293, birth.longitude(), 1e-9);
        assertTrue(t.getPerson("@I1@").getDeath().hasCoordinates());
        assertFalse(t.setPlaceCoordinates(stuttgart, 1, 1)); // already set: nothing changes
        assertFalse(t.setPlaceCoordinates("Atlantis", 1, 1));

        t.undo();
        assertFalse(t.getPerson("@I1@").getBirth().hasCoordinates());
        assertFalse(t.getPerson("@I1@").getDeath().hasCoordinates());
        assertFalse(t.isModified());
        t.redo();
        assertTrue(t.getPerson("@I1@").getBirth().hasCoordinates());
    }

    @Test
    void readsAllPersonsAndFamilies() {
        assertEquals(11, tree.getPersons().size());
        assertEquals(4, tree.getFamilies().size());
    }

    @Test
    void readsPersonDataWithUmlauts() {
        Person heinrich = tree.getPerson("@I1@");
        assertEquals("Heinrich", heinrich.getGivenName());
        assertEquals("Müller", heinrich.getSurname());
        assertEquals(Sex.MALE, heinrich.getSex());
        assertEquals("14 MAR 1920", heinrich.getBirth().date());
        assertEquals("Stuttgart, Baden-Württemberg, Deutschland", heinrich.getBirth().place());
        assertTrue(heinrich.isDeceased());
        assertEquals("1995", heinrich.getDeathYear());
        assertEquals("Schreinermeister", heinrich.getOccupation());
        assertEquals(List.of("Gründete 1950 die Schreinerei Müller in Stuttgart-Vaihingen."), heinrich.getNotes());
    }

    @Test
    void livingPersonHasNoDeath() {
        Person karl = tree.getPerson("@I3@");
        assertFalse(karl.isDeceased());
        assertNull(karl.getDeathYear());
    }

    @Test
    void approximateDateYieldsYear() {
        assertEquals("1980", tree.getPerson("@I9@").getBirthYear());
    }

    @Test
    void linksParentsChildrenAndPartners() {
        Person karl = tree.getPerson("@I3@");
        Family parents = karl.getParentFamilies().get(0);
        assertSame(tree.getPerson("@I1@"), parents.getHusband());
        assertSame(tree.getPerson("@I2@"), parents.getWife());
        assertEquals(List.of(karl, tree.getPerson("@I5@")), parents.getChildren());

        Family own = karl.getSpouseFamilies().get(0);
        assertSame(tree.getPerson("@I4@"), own.getPartnerOf(karl));
        assertEquals("26 AUG 1972", own.getMarriage().date());
        assertEquals(List.of(tree.getPerson("@I7@"), tree.getPerson("@I8@")), own.getChildren());
    }

    @Test
    void providesFatherMotherAndChildren() {
        Person thomas = tree.getPerson("@I7@");
        assertSame(tree.getPerson("@I3@"), thomas.getFather());
        assertSame(tree.getPerson("@I4@"), thomas.getMother());
        assertEquals(List.of(tree.getPerson("@I11@")), thomas.getChildren());

        Person heinrich = tree.getPerson("@I1@");
        assertNull(heinrich.getFather());
        assertNull(heinrich.getMother());
        assertEquals(List.of(tree.getPerson("@I3@"), tree.getPerson("@I5@")), heinrich.getChildren());

        assertTrue(tree.getPerson("@I8@").getChildren().isEmpty());
    }

    @Test
    void eldestChildIsDeterminedByBirthDateNotFileOrder() throws Exception {
        FamilyTree t = FamilyTree.of(new cjherm.familytreeviewer.gedcom.GedcomParser().parse("""
                0 HEAD
                0 @I1@ INDI
                1 NAME Vater /Test/
                0 @I2@ INDI
                1 NAME Jüngeres /Kind/
                1 BIRT
                2 DATE 5 MAY 1990
                0 @I3@ INDI
                1 NAME Älteres /Kind/
                1 BIRT
                2 DATE ABT 1985
                0 @I4@ INDI
                1 NAME Ohne /Datum/
                0 @F1@ FAM
                1 HUSB @I1@
                1 CHIL @I4@
                1 CHIL @I2@
                1 CHIL @I3@
                0 TRLR
                """));
        assertSame(t.getPerson("@I3@"), t.getPerson("@I1@").getEldestChild());
        assertSame(tree.getPerson("@I3@"), tree.getPerson("@I1@").getEldestChild());
        assertNull(tree.getPerson("@I8@").getEldestChild());
    }

    @Test
    void navigatesSiblingsInBirthOrder() {
        Person karl = tree.getPerson("@I3@");
        Person gertrud = tree.getPerson("@I5@");
        assertNull(karl.getOlderSibling());
        assertSame(gertrud, karl.getYoungerSibling());
        assertSame(karl, gertrud.getOlderSibling());
        assertNull(gertrud.getYoungerSibling());

        Person heinrich = tree.getPerson("@I1@");
        assertTrue(heinrich.getSiblingsInBirthOrder().isEmpty());
        assertNull(heinrich.getOlderSibling());
        assertNull(heinrich.getYoungerSibling());
    }

    @Test
    void siblingsWithoutBirthDateComeLast() throws Exception {
        FamilyTree t = FamilyTree.of(new cjherm.familytreeviewer.gedcom.GedcomParser().parse("""
                0 HEAD
                0 @I1@ INDI
                1 NAME Ohne /Datum/
                0 @I2@ INDI
                1 NAME Jung /Kind/
                1 BIRT
                2 DATE 1990
                0 @I3@ INDI
                1 NAME Alt /Kind/
                1 BIRT
                2 DATE 1985
                0 @F1@ FAM
                1 CHIL @I1@
                1 CHIL @I2@
                1 CHIL @I3@
                0 TRLR
                """));
        Person ohne = t.getPerson("@I1@");
        Person jung = t.getPerson("@I2@");
        Person alt = t.getPerson("@I3@");
        assertEquals(List.of(alt, jung, ohne), ohne.getSiblingsInBirthOrder());
        assertSame(jung, ohne.getOlderSibling());
        assertNull(ohne.getYoungerSibling());
        assertNull(alt.getOlderSibling());
    }

    @Test
    void childrenInBirthOrderWithoutDateLastInFileOrder() throws Exception {
        FamilyTree t = FamilyTree.of(new cjherm.familytreeviewer.gedcom.GedcomParser().parse("""
                0 HEAD
                0 @I1@ INDI
                1 NAME Ohne /Datum/
                0 @I2@ INDI
                1 NAME Jung /Kind/
                1 BIRT
                2 DATE 3 MAR 1990
                0 @I3@ INDI
                1 NAME Alt /Kind/
                1 BIRT
                2 DATE 1985
                0 @I4@ INDI
                1 NAME Auch ohne /Datum/
                0 @I5@ INDI
                1 NAME Mittel /Kind/
                1 BIRT
                2 DATE ABT 1988
                0 @F1@ FAM
                1 CHIL @I1@
                1 CHIL @I2@
                1 CHIL @I3@
                1 CHIL @I4@
                1 CHIL @I5@
                0 TRLR
                """));
        Family family = t.getFamilies().iterator().next();
        assertEquals(List.of("@I3@", "@I5@", "@I2@", "@I1@", "@I4@"),
                family.getChildrenInBirthOrder().stream().map(Person::getId).toList());
        assertEquals("@I1@", family.getChildren().get(0).getId(), "the file order stays");
    }
}
