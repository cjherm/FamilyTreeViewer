package de.familytreeviewer.model;

import org.junit.jupiter.api.BeforeAll;
import org.junit.jupiter.api.Test;

import java.nio.file.Path;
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
        tree = FamilyTree.load(Path.of("samples/familie-mueller.ged"));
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
}
