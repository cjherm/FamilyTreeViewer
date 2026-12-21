package cjherm.familytreeviewer.model;

import cjherm.familytreeviewer.TestData;
import cjherm.familytreeviewer.gedcom.GedcomNode;
import org.junit.jupiter.api.BeforeEach;
import org.junit.jupiter.api.Test;

import java.time.MonthDay;
import java.util.ArrayList;

import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertFalse;
import static org.junit.jupiter.api.Assertions.assertNull;
import static org.junit.jupiter.api.Assertions.assertTrue;

class ChroniclePreferencesTest {

    private static final ChroniclePreferences ON = new ChroniclePreferences(true, NameDays.Calendar.POLISH);
    private static final ChroniclePreferences OFF = new ChroniclePreferences(false, NameDays.Calendar.POLISH);

    private FamilyTree tree;

    @BeforeEach
    void load() throws Exception {
        tree = TestData.sampleTree();
    }

    private GedcomNode head() {
        return tree.getRecords().get(0);
    }

    @Test
    void aChronicleWithoutOwnValuesUsesTheDefaults() {
        assertEquals(ON, tree.getPreferences(ON));
        assertEquals(OFF, tree.getPreferences(OFF));
    }

    @Test
    void storedInTheHeaderAsOneUndoStep() {
        assertTrue(tree.setPreferences(OFF, false));
        assertEquals("N", head().childValue(FamilyTree.NAME_DAYS_TAG));
        assertEquals("POLISH", head().childValue(FamilyTree.NAME_DAY_CALENDAR_TAG));
        assertEquals(OFF, tree.getPreferences(ON), "the stored value wins over the default");
        assertTrue(tree.isModified());

        tree.undo();
        assertNull(head().childValue(FamilyTree.NAME_DAYS_TAG));
        assertEquals(ON, tree.getPreferences(ON));
    }

    @Test
    void mediaAreCopiedUnlessTheChronicleSaysOtherwise() {
        assertEquals(MediaStorage.COPY, tree.getMediaStorage());
        ChroniclePreferences link = new ChroniclePreferences(true, NameDays.Calendar.POLISH, MediaStorage.LINK);
        assertTrue(tree.setPreferences(link, false));
        assertEquals("LINK", head().childValue(FamilyTree.MEDIA_TAG));
        assertEquals(MediaStorage.LINK, tree.getMediaStorage());
        assertEquals(link, tree.getPreferences(ON));
        tree.undo();
        assertEquals(MediaStorage.COPY, tree.getMediaStorage());
    }

    @Test
    void unchangedValuesAreNoStep() {
        tree.setPreferences(ON, false);
        assertFalse(tree.setPreferences(ON, false));
    }

    @Test
    void switchingOffCanRemoveTheNameDaysInTheSameStep() {
        Person karl = tree.getPerson("@I3@");
        tree.updatePerson(karl, PersonData.of(karl).withNameDay(MonthDay.of(6, 29)));
        assertEquals(1, tree.countNameDays());

        assertTrue(tree.setPreferences(OFF, true));
        assertEquals(0, tree.countNameDays());

        tree.undo();
        assertEquals(1, tree.countNameDays(), "undo brings the name days back");
        assertNull(head().childValue(FamilyTree.NAME_DAYS_TAG));
    }

    @Test
    void aTreeWithoutHeaderGetsOne() {
        FamilyTree empty = FamilyTree.of(new ArrayList<>());
        assertTrue(empty.setPreferences(OFF, false));
        assertEquals("HEAD", empty.getRecords().get(0).getTag());
        empty.undo();
        assertTrue(empty.getRecords().isEmpty());
    }

    @Test
    void theChronicleIdIsKept() {
        assertNull(tree.getChronicleId());
        assertEquals("abc", tree.ensureChronicleId("abc"));
        assertEquals("abc", tree.ensureChronicleId("def"), "an existing ID never changes");
        assertEquals("abc", head().childValue(FamilyTree.ID_TAG));
        assertFalse(tree.isModified(), "not a change of the user's data");
    }
}
