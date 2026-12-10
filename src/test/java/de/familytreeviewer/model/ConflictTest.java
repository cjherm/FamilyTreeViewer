package de.familytreeviewer.model;

import org.junit.jupiter.api.BeforeEach;
import org.junit.jupiter.api.Test;

import java.nio.file.Path;
import java.util.List;
import java.util.Set;

import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertFalse;
import static org.junit.jupiter.api.Assertions.assertTrue;

class ConflictTest {

    private FamilyTree tree;
    private Person heinrich, anna, karl, gertrud, thomas, sabine, ingrid, lena;

    @BeforeEach
    void load() throws Exception {
        tree = FamilyTree.load(Path.of("src/test/resources/familie-mueller.ged"));
        heinrich = tree.getPerson("@I1@");
        anna = tree.getPerson("@I2@");
        karl = tree.getPerson("@I3@");
        ingrid = tree.getPerson("@I4@");
        gertrud = tree.getPerson("@I5@");
        thomas = tree.getPerson("@I7@");
        sabine = tree.getPerson("@I8@");
        lena = tree.getPerson("@I11@");
    }

    @Test
    void flagsWithoutConflictAreStoredAsGedcom() {
        PersonData d = PersonData.of(lena);
        assertTrue(tree.findNewConflicts(lena, d.withNoChildren(true).withNoSiblings(true)).isEmpty());

        tree.updatePerson(lena, d.withNoChildren(true).withNoSiblings(true));

        assertTrue(lena.hasNoChildrenFlag());
        assertTrue(lena.hasNoSiblingsFlag());
        assertEquals("0", lena.getNode().childValue("NCHI"));
        assertEquals("Y", lena.getNode().childValue("_NOSIBLINGS"));
        assertFalse(lena.hasConflict());

        tree.updatePerson(lena, PersonData.of(lena).withNoChildren(false).withNoSiblings(false));
        assertTrue(lena.getNode().child("NCHI").isEmpty());
        assertTrue(lena.getNode().child("_NOSIBLINGS").isEmpty());
    }

    @Test
    void detectsNewNoChildrenConflict() {
        List<Conflict> conflicts = tree.findNewConflicts(karl, PersonData.of(karl).withNoChildren(true));
        assertEquals(1, conflicts.size());
        assertEquals(Conflict.Type.NO_CHILDREN, conflicts.get(0).type());
        assertEquals(List.of(thomas, sabine), conflicts.get(0).others());
    }

    @Test
    void detectsNewNoSiblingsConflict() {
        List<Conflict> conflicts = tree.findNewConflicts(karl, PersonData.of(karl).withNoSiblings(true));
        assertEquals(1, conflicts.size());
        assertEquals(Conflict.Type.NO_SIBLINGS, conflicts.get(0).type());
        assertEquals(List.of(gertrud), conflicts.get(0).others());
    }

    @Test
    void keepBothMarksBothSidesAsConflict() {
        tree.updatePerson(karl, PersonData.of(karl).withNoChildren(true).withNoSiblings(true));

        assertEquals(List.of(thomas, sabine), karl.getNoChildrenConflicts());
        assertEquals(List.of(heinrich, anna), karl.getNoSiblingsConflicts());
        assertTrue(karl.hasConflict());
        assertTrue(thomas.hasConflict());     // Elternteil sagt „keine Kinder“
        assertTrue(heinrich.hasConflict());   // eigenes Kind sagt „keine Geschwister“
        assertEquals(List.of(karl), heinrich.getSpouseFamilies().get(0).getNoSiblingsConflicts());
        assertFalse(lena.hasConflict());

        // bereits gesetzte Angaben werden nicht erneut als neuer Konflikt gemeldet
        assertTrue(tree.findNewConflicts(karl, PersonData.of(karl)).isEmpty());
    }

    @Test
    void flagIsRightRemovesChildrenFromFamily() {
        tree.updatePerson(karl, PersonData.of(karl).withNoChildren(true), Set.of(Conflict.Type.NO_CHILDREN));

        assertTrue(karl.getChildren().isEmpty());
        assertTrue(ingrid.getChildren().isEmpty());      // auch beim Partner
        assertTrue(thomas.getParentFamilies().isEmpty());
        assertTrue(thomas.getNode().child("FAMC").isEmpty());
        assertTrue(tree.getFamily("@F2@").getNode().children("CHIL").isEmpty());
        assertFalse(karl.hasConflict());
        assertEquals(List.of(lena), thomas.getChildren()); // eigene Familie von Thomas bleibt
    }

    @Test
    void flagIsRightRemovesSiblingsFromParentsFamily() {
        tree.updatePerson(karl, PersonData.of(karl).withNoSiblings(true), Set.of(Conflict.Type.NO_SIBLINGS));

        assertTrue(karl.getSiblings().isEmpty());
        assertEquals(List.of(karl), heinrich.getChildren());
        assertTrue(gertrud.getParentFamilies().isEmpty());
        assertFalse(karl.hasConflict());
        assertFalse(heinrich.hasConflict());
    }

    @Test
    void undoRestoresRemovedLinksInOneStep() {
        tree.updatePerson(karl, PersonData.of(karl).withNoChildren(true), Set.of(Conflict.Type.NO_CHILDREN));

        tree.undo();

        assertFalse(tree.canUndo());
        assertFalse(karl.hasNoChildrenFlag());
        assertEquals(List.of(thomas, sabine), karl.getChildren());
        assertEquals(karl, thomas.getFather());
        assertEquals("@F2@", thomas.getNode().childValue("FAMC"));

        tree.redo();
        assertTrue(karl.getChildren().isEmpty());
        assertTrue(thomas.getParentFamilies().isEmpty());
    }

    @Test
    void readsNchiZeroFromImportedFileAsKnownNoChildren() throws Exception {
        FamilyTree t = FamilyTree.of(new de.familytreeviewer.gedcom.GedcomParser().parse("""
                0 HEAD
                0 @I1@ INDI
                1 NAME Otto /Ohnekind/
                1 NCHI 0
                0 @I2@ INDI
                1 NAME Eva /Drei/
                1 NCHI 3
                0 TRLR
                """));
        assertTrue(t.getPerson("@I1@").hasNoChildrenFlag());
        assertFalse(t.getPerson("@I2@").hasNoChildrenFlag());
    }
}
