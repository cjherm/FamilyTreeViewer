package cjherm.familytreeviewer.chronicle;

import cjherm.familytreeviewer.TestData;
import cjherm.familytreeviewer.model.FamilyTree;
import cjherm.familytreeviewer.model.Person;
import cjherm.familytreeviewer.model.PersonData;
import cjherm.familytreeviewer.ui.common.ErrorText;
import org.junit.jupiter.api.Test;
import org.junit.jupiter.api.io.TempDir;

import java.io.IOException;
import java.nio.file.Files;
import java.nio.file.Path;
import java.nio.file.attribute.FileTime;
import java.time.Instant;
import java.time.temporal.ChronoUnit;
import java.util.List;
import java.util.Map;
import java.util.Optional;

import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertFalse;
import static org.junit.jupiter.api.Assertions.assertNull;
import static org.junit.jupiter.api.Assertions.assertThrows;
import static org.junit.jupiter.api.Assertions.assertTrue;

class ChronicleDocumentTest {

    @TempDir
    Path dir;

    @TempDir
    Path autosaveRoot;

    /** Sample family tree, saved once as a chronicle. */
    private Path sampleChronicle() throws Exception {
        Path ged = dir.resolve("familie.ged");
        TestData.copySample(ged);
        Path chronicle = dir.resolve("familie.chronik");
        try (ChronicleDocument doc = open(ged, null)) {
            doc.saveAs(chronicle);
        }
        // make the saved file "older", so later changes are certainly newer
        Files.setLastModifiedTime(chronicle, FileTime.from(Instant.now().minus(1, ChronoUnit.HOURS)));
        return chronicle;
    }

    private ChronicleDocument open(Path file, Autosave.Recovery recovery) throws Exception {
        return ChronicleDocument.open(file, recovery, autosaveRoot);
    }

    private static void rename(ChronicleDocument doc, String id, String givenName) throws IOException {
        Person person = doc.getTree().getPerson(id);
        PersonData d = PersonData.of(person);
        doc.getTree().updatePerson(person, new PersonData(givenName, d.surname(), d.sex(), d.birthDate(),
                d.birthPlace(), d.deceased(), d.deathDate(), d.deathPlace(), d.occupation(), d.notes(), false, false));
        doc.writeWorkingCopy();
    }

    @Test
    void editsGoToWorkingDirectoryUntilSaved() throws Exception {
        Path chronicle = sampleChronicle();
        byte[] saved = Files.readAllBytes(chronicle);
        try (ChronicleDocument doc = open(chronicle, null)) {
            assertTrue(doc.getWorkingDirectory().startsWith(autosaveRoot));
            assertFalse(doc.isModified());

            rename(doc, "@I3@", "Karl-Heinz");

            assertTrue(doc.isModified());
            assertTrue(Files.readString(doc.getWorkingDirectory().resolve(ChronicleArchive.XML_ENTRY))
                    .contains("Karl-Heinz /Müller/"));
            assertEquals(new String(saved, "ISO-8859-1"), new String(Files.readAllBytes(chronicle), "ISO-8859-1"));

            doc.save();
            assertFalse(doc.isModified());
            assertFalse(Files.exists(chronicle.resolveSibling("familie.chronik.saving")));
        }
        try (ChronicleDocument reopened = open(chronicle, null)) {
            assertEquals("Karl-Heinz", reopened.getTree().getPerson("@I3@").getGivenName());
            assertEquals(11, reopened.getTree().getPersons().size());
        }
    }

    @Test
    void closeRemovesWorkingDirectory() throws Exception {
        ChronicleDocument doc = open(sampleChronicle(), null);
        Path workingDir = doc.getWorkingDirectory();
        doc.close();
        assertFalse(Files.exists(workingDir));
    }

    @Test
    void saveAsWritesNewFileAndKeepsOriginal() throws Exception {
        Path original = sampleChronicle();
        Path newFile = dir.resolve("neu.chronik");
        try (ChronicleDocument doc = open(original, null)) {
            rename(doc, "@I2@", "Anna Maria");
            doc.saveAs(newFile);
            assertEquals(newFile.toAbsolutePath(), doc.getFile());

            // further saves go to the new file
            rename(doc, "@I3@", "Carl");
            doc.save();
        }
        try (ChronicleDocument reopened = open(newFile, null)) {
            assertEquals("Anna Maria", reopened.getTree().getPerson("@I2@").getGivenName());
            assertEquals("Carl", reopened.getTree().getPerson("@I3@").getGivenName());
        }
        try (ChronicleDocument reopened = open(original, null)) {
            assertEquals("Anna", reopened.getTree().getPerson("@I2@").getGivenName());
        }
    }

    @Test
    void unsavedChangesCanBeRecoveredAfterCrash() throws Exception {
        Path chronicle = sampleChronicle();
        ChronicleDocument crashed = open(chronicle, null);
        rename(crashed, "@I3@", "Karl-Heinz");
        crashed.closeLikeCrash();

        Optional<Autosave.Recovery> recovery = Autosave.find(autosaveRoot, chronicle);
        assertTrue(recovery.isPresent());
        assertTrue(recovery.get().changedAt().isAfter(recovery.get().savedAt()));

        try (ChronicleDocument restored = open(chronicle, recovery.get())) {
            assertEquals("Karl-Heinz", restored.getTree().getPerson("@I3@").getGivenName());
            assertTrue(restored.isModified(), "restored state counts as unsaved");
            assertFalse(restored.getTree().canUndo());
            restored.save();
        }
        assertTrue(Autosave.find(autosaveRoot, chronicle).isEmpty(), "cleaned up after saving and closing");
        try (ChronicleDocument reopened = open(chronicle, null)) {
            assertEquals("Karl-Heinz", reopened.getTree().getPerson("@I3@").getGivenName());
        }
    }

    @Test
    void openEditDialogIsOfferedAfterCrashEvenWhenSaved() throws Exception {
        Path chronicle = sampleChronicle();
        ChronicleDocument crashed = open(chronicle, null);
        crashed.writeDraft(Map.of("givenName", "Kärl\nHeinz", "context.person", "@I3@"));
        crashed.closeLikeCrash();

        Autosave.Recovery recovery = Autosave.find(autosaveRoot, chronicle).orElseThrow();
        assertTrue(recovery.draft());
        assertFalse(recovery.unsaved());
        try (ChronicleDocument restored = open(chronicle, recovery)) {
            assertFalse(restored.isModified(), "only the dialog was unfinished: the chronicle stays saved");
            assertEquals(Map.of("givenName", "Kärl\nHeinz", "context.person", "@I3@"),
                    restored.readDraft().orElseThrow());
            restored.deleteDraft();
            assertTrue(restored.readDraft().isEmpty());
        }
        assertTrue(Autosave.find(autosaveRoot, chronicle).isEmpty(), "closed normally: nothing to restore");
    }

    @Test
    void closingNormallyDropsTheDraft() throws Exception {
        Path chronicle = sampleChronicle();
        try (ChronicleDocument doc = open(chronicle, null)) {
            doc.writeDraft(Map.of("givenName", "Karl"));
        }
        assertTrue(Autosave.find(autosaveRoot, chronicle).isEmpty());
    }

    /** A new chronicle with one person "Erika Neu" (not saved). */
    private ChronicleDocument newWithPerson() throws IOException {
        ChronicleDocument doc = ChronicleDocument.createNew(autosaveRoot);
        FamilyTree.NewPerson added = doc.getTree().addPerson();
        PersonData d = PersonData.of(added.person());
        added.commit(new PersonData("Erika", "Neu", d.sex(), null, null, false, null, null, null, List.of(), false,
                false), null);
        doc.writeWorkingCopy();
        return doc;
    }

    @Test
    void newChronicleIsSavedAsAFileAndOpensAgain() throws Exception {
        Path target = dir.resolve("neu.chronik");
        try (ChronicleDocument doc = ChronicleDocument.createNew(autosaveRoot)) {
            assertTrue(doc.isNew());
            assertNull(doc.getFile());
            assertFalse(doc.isModified(), "nothing entered yet: nothing to save");
        }
        try (ChronicleDocument doc = newWithPerson()) {
            assertTrue(doc.isModified());
            assertThrows(IllegalStateException.class, doc::save);
            doc.saveAs(target);
            assertFalse(doc.isNew());
            assertEquals(target, doc.getFile());
        }
        try (ChronicleDocument reopened = open(target, null)) {
            assertEquals(1, reopened.getTree().getPersons().size());
            assertEquals("Erika", reopened.getTree().getPersons().iterator().next().getGivenName());
        }
    }

    @Test
    void unsavedNewChronicleIsOfferedAfterCrash() throws Exception {
        ChronicleDocument.createNew(autosaveRoot).closeLikeCrash(); // empty: nothing to offer
        newWithPerson().closeLikeCrash();

        List<Autosave.Recovery> found = Autosave.findNew(autosaveRoot);
        assertEquals(1, found.size());
        try (var dirs = Files.list(autosaveRoot)) {
            assertEquals(1, dirs.count(), "the empty new chronicle is deleted");
        }
        try (ChronicleDocument restored = ChronicleDocument.restoreNew(found.get(0))) {
            assertTrue(restored.isNew());
            assertTrue(restored.isModified());
            assertEquals("Erika", restored.getTree().getPersons().iterator().next().getGivenName());
        }
        assertTrue(Autosave.findNew(autosaveRoot).isEmpty(), "closed normally: nothing to restore");
    }

    @Test
    void newChronicleIsNotOfferedWhenOpeningAFile() throws Exception {
        Path chronicle = sampleChronicle();
        newWithPerson().closeLikeCrash();
        assertTrue(Autosave.find(autosaveRoot, chronicle).isEmpty());
        assertEquals(1, Autosave.findNew(autosaveRoot).size(), "kept for the next start");
    }

    @Test
    void discardedRecoveryIsDeleted() throws Exception {
        Path chronicle = sampleChronicle();
        ChronicleDocument crashed = open(chronicle, null);
        rename(crashed, "@I3@", "Karl-Heinz");
        crashed.closeLikeCrash();

        Autosave.discard(Autosave.find(autosaveRoot, chronicle).orElseThrow());
        assertTrue(Autosave.find(autosaveRoot, chronicle).isEmpty());
        try (ChronicleDocument reopened = open(chronicle, null)) {
            assertEquals("Karl", reopened.getTree().getPerson("@I3@").getGivenName());
        }
    }

    @Test
    void crashWithoutChangesOrOlderThanFileOffersNothing() throws Exception {
        Path chronicle = sampleChronicle();
        open(chronicle, null).closeLikeCrash(); // no changes
        assertTrue(Autosave.find(autosaveRoot, chronicle).isEmpty());

        ChronicleDocument crashed = open(chronicle, null);
        rename(crashed, "@I3@", "Karl-Heinz");
        crashed.closeLikeCrash();
        // the file was saved afterwards (e.g. with another program)
        Files.setLastModifiedTime(chronicle, FileTime.from(Instant.now().plus(1, ChronoUnit.HOURS)));
        assertTrue(Autosave.find(autosaveRoot, chronicle).isEmpty());
        try (var dirs = Files.list(autosaveRoot)) {
            assertEquals(0, dirs.count(), "stale backups are deleted");
        }
    }

    @Test
    @SuppressWarnings("try") // "first" only keeps the file locked
    void sameFileCannotBeOpenedTwice() throws Exception {
        Path chronicle = sampleChronicle();
        try (ChronicleDocument first = open(chronicle, null)) {
            IOException e = assertThrows(IOException.class, () -> open(chronicle, null));
            assertTrue(ErrorText.of(e).contains("bereits"));
        }
        open(chronicle, null).close(); // possible again after closing
    }

    @Test
    void importedGedcomIsAutosavedToo() throws Exception {
        Path ged = dir.resolve("import.ged");
        TestData.copySample(ged);
        Files.setLastModifiedTime(ged, FileTime.from(Instant.now().minus(1, ChronoUnit.HOURS)));
        ChronicleDocument crashed = open(ged, null);
        rename(crashed, "@I3@", "Karl-Heinz");
        crashed.closeLikeCrash();

        Autosave.Recovery recovery = Autosave.find(autosaveRoot, ged).orElseThrow();
        try (ChronicleDocument restored = open(ged, recovery)) {
            assertTrue(restored.isImported());
            assertEquals("Karl-Heinz", restored.getTree().getPerson("@I3@").getGivenName());
        }
    }

    @Test
    void saveAsCreatesTheFolderOfTheChronicle() throws Exception {
        Path target = ChronicleName.file(dir.resolve("FamilyTreeViewer"), "MeineChronik1");
        try (ChronicleDocument doc = ChronicleDocument.createNew(autosaveRoot)) {
            assertFalse(doc.isWrittenInThisSession());
            doc.saveAs(target);
            assertTrue(doc.isWrittenInThisSession());
        }
        assertTrue(Files.isRegularFile(target));
    }

    @Test
    void moveDeletesThePreviousFileAndItsEmptyFolder() throws Exception {
        Path base = dir.resolve("FamilyTreeViewer");
        Path first = ChronicleName.file(base, "Alt");
        Path second = ChronicleName.file(base, "Neu");
        try (ChronicleDocument doc = ChronicleDocument.createNew(autosaveRoot)) {
            doc.saveAs(first);
            assertTrue(doc.moveTo(second));
            assertEquals(second, doc.getFile());
        }
        assertTrue(Files.isRegularFile(second));
        assertFalse(Files.exists(first.getParent()), "the empty folder of the old name is gone");
    }

    @Test
    void moveKeepsAFolderThatHoldsOtherFiles() throws Exception {
        Path loose = dir.resolve("familie.chronik"); // a chronicle saved before chronicles had their own folders
        Files.writeString(dir.resolve("notizen.txt"), "bleibt");
        Path target = ChronicleName.file(dir.resolve("FamilyTreeViewer"), "Familie");
        try (ChronicleDocument doc = ChronicleDocument.createNew(autosaveRoot)) {
            doc.saveAs(loose);
            assertTrue(doc.moveTo(target));
        }
        assertFalse(Files.exists(loose));
        assertTrue(Files.exists(dir.resolve("notizen.txt")));
    }
}
