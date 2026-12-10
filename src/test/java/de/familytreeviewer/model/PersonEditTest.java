package de.familytreeviewer.model;

import de.familytreeviewer.gedcom.GedcomNode;
import de.familytreeviewer.gedcom.GedcomParser;
import org.junit.jupiter.api.BeforeEach;
import org.junit.jupiter.api.Test;

import java.nio.file.Path;
import java.util.List;

import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertFalse;
import static org.junit.jupiter.api.Assertions.assertNull;
import static org.junit.jupiter.api.Assertions.assertTrue;

class PersonEditTest {

    private FamilyTree tree;

    @BeforeEach
    void load() throws Exception {
        tree = FamilyTree.load(Path.of("src/test/resources/familie-mueller.ged"));
    }

    @Test
    void unchangedDataKeepsGedcomStructure() {
        Person heinrich = tree.getPerson("@I1@");
        String before = dump(heinrich.getNode());
        assertFalse(tree.updatePerson(heinrich, PersonData.of(heinrich)));
        assertEquals(before, dump(heinrich.getNode()));
        assertFalse(tree.isModified());
    }

    @Test
    void updatesModelAndGedcomNodes() {
        Person karl = tree.getPerson("@I3@");
        assertFalse(tree.isModified());

        tree.updatePerson(karl, new PersonData("Karl Heinz", "Müller-Weber", Sex.MALE,
                "ABT 1948", "Ulm", true, "3 JAN 2025", null, "Rentner",
                List.of("Erste Notiz", "Zweite Notiz"), false, false));

        assertEquals("Karl Heinz", karl.getGivenName());
        assertEquals("Müller-Weber", karl.getSurname());
        assertEquals("ABT 1948", karl.getBirth().date());
        assertEquals("Ulm", karl.getBirth().place());
        assertTrue(karl.isDeceased());
        assertEquals("2025", karl.getDeathYear());
        assertEquals("Rentner", karl.getOccupation());
        assertEquals(List.of("Erste Notiz", "Zweite Notiz"), karl.getNotes());

        GedcomNode node = karl.getNode();
        assertEquals("Karl Heinz /Müller-Weber/", node.childValue("NAME"));
        assertEquals("Karl Heinz", node.child("NAME").orElseThrow().childValue("GIVN"));
        assertEquals("3 JAN 2025", node.child("DEAT").orElseThrow().childValue("DATE"));
        assertEquals(2, node.children("NOTE").size());
        // Familienverknüpfungen bleiben erhalten
        assertEquals("@F1@", node.childValue("FAMC"));
        assertEquals("@F2@", node.childValue("FAMS"));
    }

    @Test
    void removingDataRemovesGedcomLines() {
        Person heinrich = tree.getPerson("@I1@");
        tree.updatePerson(heinrich, new PersonData("Heinrich", "Müller", Sex.MALE,
                null, null, false, null, null, null, List.of(""), false, false));

        GedcomNode node = heinrich.getNode();
        assertTrue(node.child("BIRT").isEmpty());
        assertTrue(node.child("DEAT").isEmpty());
        assertTrue(node.child("OCCU").isEmpty());
        assertTrue(node.child("NOTE").isEmpty());
        assertNull(heinrich.getBirth());
        assertFalse(heinrich.isDeceased());
    }

    @Test
    void deceasedWithoutDetailsIsMarkedWithY() {
        Person karl = tree.getPerson("@I3@");
        PersonData data = PersonData.of(karl);
        tree.updatePerson(karl, new PersonData(data.givenName(), data.surname(), data.sex(),
                data.birthDate(), data.birthPlace(), true, null, null, data.occupation(), data.notes(), false, false));

        assertEquals("Y", karl.getNode().childValue("DEAT"));
        assertTrue(karl.isDeceased());
    }

    @Test
    void editingReferencedNoteChangesNoteRecord() throws Exception {
        FamilyTree t = FamilyTree.of(new GedcomParser().parse("""
                0 HEAD
                0 @I1@ INDI
                1 NAME Anna /Test/
                1 NOTE @N1@
                0 @N1@ NOTE Alter Text
                0 TRLR
                """));
        Person anna = t.getPerson("@I1@");
        PersonData d = PersonData.of(anna);
        t.updatePerson(anna, new PersonData(d.givenName(), d.surname(), d.sex(), null, null,
                false, null, null, null, List.of("Neuer Text"), false, false));

        assertEquals("@N1@", anna.getNode().childValue("NOTE"));
        assertEquals("Neuer Text", t.getRecords().get(2).getValue());
        assertEquals(List.of("Neuer Text"), anna.getNotes());
    }

    private static String dump(GedcomNode node) {
        StringBuilder sb = new StringBuilder(node.toString()).append('\n');
        node.getChildren().forEach(c -> sb.append(dump(c)));
        return sb.toString();
    }
}
