package cjherm.familytreeviewer.model;

import cjherm.familytreeviewer.chronicle.ChronicleDocument;
import cjherm.familytreeviewer.gedcom.GedcomNode;
import cjherm.familytreeviewer.gedcom.GedcomParser;
import cjherm.familytreeviewer.ui.format.EditText;
import org.junit.jupiter.api.BeforeEach;
import org.junit.jupiter.api.Test;
import org.junit.jupiter.api.io.TempDir;

import java.nio.file.Files;
import java.nio.file.Path;
import java.util.List;

import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertFalse;
import static org.junit.jupiter.api.Assertions.assertNull;
import static org.junit.jupiter.api.Assertions.assertSame;
import static org.junit.jupiter.api.Assertions.assertTrue;

class EditHistoryTest {

    private FamilyTree tree;
    private Person karl;

    @BeforeEach
    void load() throws Exception {
        tree = FamilyTree.load(Path.of("src/test/resources/familie-mueller.ged"));
        karl = tree.getPerson("@I3@");
    }

    private static PersonData renamed(Person person, String givenName) {
        PersonData d = PersonData.of(person);
        return new PersonData(givenName, d.surname(), d.sex(), d.birthDate(), d.birthPlace(),
                d.deceased(), d.deathDate(), d.deathPlace(), d.occupation(), d.notes(), false, false);
    }

    @Test
    void nothingToUndoInitially() {
        assertFalse(tree.canUndo());
        assertFalse(tree.canRedo());
        assertNull(tree.getUndoDescription());
    }

    @Test
    void undoRestoresExactStateAndRedoReapplies() {
        String original = dump(karl.getNode());

        tree.updatePerson(karl, renamed(karl, "Carl"));
        String changed = dump(karl.getNode());
        assertTrue(tree.canUndo());
        assertEquals("„Carl Müller“ bearbeiten", EditText.of(tree.getUndoDescription()));

        assertSame(karl, tree.undo());
        assertEquals(original, dump(karl.getNode()));
        assertEquals("Karl", karl.getGivenName());
        assertFalse(tree.canUndo());
        assertTrue(tree.canRedo());

        assertSame(karl, tree.redo());
        assertEquals(changed, dump(karl.getNode()));
        assertEquals("Carl", karl.getGivenName());
        assertFalse(tree.canRedo());
    }

    @Test
    void undoRestoresDetailsTheDialogDoesNotShow() throws Exception {
        FamilyTree t = FamilyTree.of(new GedcomParser().parse("""
                0 HEAD
                0 @I1@ INDI
                1 NAME Otto /Alt/
                1 DEAT
                2 DATE 1900
                2 SOUR @S1@
                3 PAGE Seite 12
                0 TRLR
                """));
        Person otto = t.getPerson("@I1@");
        String original = dump(otto.getNode());
        PersonData d = PersonData.of(otto);
        t.updatePerson(otto, new PersonData(d.givenName(), d.surname(), d.sex(), null, null,
                false, null, null, null, d.notes(), false, false));
        assertTrue(otto.getNode().child("DEAT").isEmpty());

        t.undo();

        assertEquals(original, dump(otto.getNode()));
        assertTrue(otto.isDeceased());
    }

    @Test
    void undoRestoresSharedNoteRecord() throws Exception {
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
        assertEquals("Neuer Text", t.getRecords().get(2).getValue());

        t.undo();

        assertEquals("Alter Text", t.getRecords().get(2).getValue());
        assertEquals(List.of("Alter Text"), anna.getNotes());
    }

    @Test
    void newEditClearsRedo() {
        tree.updatePerson(karl, renamed(karl, "Carl"));
        tree.undo();
        assertTrue(tree.canRedo());

        tree.updatePerson(karl, renamed(karl, "Karlo"));

        assertFalse(tree.canRedo());
    }

    @Test
    void keepsAtMostMaxUndoSteps() {
        for (int i = 1; i <= EditHistory.MAX_UNDO_STEPS + 5; i++) {
            tree.updatePerson(karl, renamed(karl, "Karl " + i));
        }
        int undone = 0;
        while (tree.canUndo()) {
            tree.undo();
            undone++;
        }
        assertEquals(EditHistory.MAX_UNDO_STEPS, undone);
        assertEquals("Karl 5", karl.getGivenName());
        assertTrue(tree.isModified());
    }

    @Test
    void maxUndoStepsCanBeChanged() {
        assertEquals(EditHistory.MAX_UNDO_STEPS, tree.getMaxUndoSteps());
        tree.setMaxUndoSteps(3);
        for (int i = 1; i <= 5; i++) {
            tree.updatePerson(karl, renamed(karl, "Karl " + i));
        }
        int undone = 0;
        while (tree.canUndo()) {
            tree.undo();
            undone++;
        }
        assertEquals(3, undone);
        assertEquals("Karl 2", karl.getGivenName());
    }

    @Test
    void loweringMaxUndoStepsDropsOldestSteps() {
        for (int i = 1; i <= 5; i++) {
            tree.updatePerson(karl, renamed(karl, "Karl " + i));
        }
        tree.setMaxUndoSteps(2);
        tree.undo();
        tree.undo();
        assertFalse(tree.canUndo());
        assertEquals("Karl 3", karl.getGivenName());
        assertTrue(tree.isModified());
    }

    @Test
    void undoingBackToSavedStateClearsModified(@TempDir Path dir) throws Exception {
        Path copy = dir.resolve("familie.ged");
        Files.copy(Path.of("src/test/resources/familie-mueller.ged"), copy);
        try (ChronicleDocument file = ChronicleDocument.open(copy)) {
            file.saveAs(dir.resolve("familie.chronik")); // an imported GEDCOM file counts as unsaved until then
            FamilyTree t = file.getTree();
            Person k = t.getPerson("@I3@");

            t.updatePerson(k, renamed(k, "Carl"));
            assertTrue(file.isModified());
            t.undo();
            assertFalse(file.isModified());

            t.redo();
            file.save();
            assertFalse(file.isModified());
            t.undo();
            assertTrue(file.isModified());
            t.redo();
            assertFalse(file.isModified());
        }
    }

    private static String dump(GedcomNode node) {
        StringBuilder sb = new StringBuilder(node.toString()).append('\n');
        node.getChildren().forEach(c -> sb.append(dump(c)));
        return sb.toString();
    }
}
