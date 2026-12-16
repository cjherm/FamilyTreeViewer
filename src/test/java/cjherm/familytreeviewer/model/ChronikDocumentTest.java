package cjherm.familytreeviewer.model;

import cjherm.familytreeviewer.chronik.ChronikArchive;
import org.junit.jupiter.api.Test;
import org.junit.jupiter.api.io.TempDir;

import java.io.IOException;
import java.nio.file.Files;
import java.nio.file.Path;
import java.nio.file.attribute.FileTime;
import java.time.Instant;
import java.time.temporal.ChronoUnit;
import java.util.Optional;

import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertFalse;
import static org.junit.jupiter.api.Assertions.assertThrows;
import static org.junit.jupiter.api.Assertions.assertTrue;

class ChronikDocumentTest {

    @TempDir
    Path dir;

    @TempDir
    Path autosaveRoot;

    /** Sample family tree, saved once as a chronik. */
    private Path sampleChronik() throws Exception {
        Path ged = dir.resolve("familie.ged");
        Files.copy(Path.of("src/test/resources/familie-mueller.ged"), ged);
        Path chronik = dir.resolve("familie.chronik");
        try (ChronikDocument doc = open(ged, null)) {
            doc.saveAs(chronik);
        }
        // make the saved file "older", so later changes are certainly newer
        Files.setLastModifiedTime(chronik, FileTime.from(Instant.now().minus(1, ChronoUnit.HOURS)));
        return chronik;
    }

    private ChronikDocument open(Path file, Autosave.Recovery recovery) throws Exception {
        return ChronikDocument.open(file, recovery, autosaveRoot);
    }

    private static void rename(ChronikDocument doc, String id, String givenName) throws IOException {
        Person person = doc.getTree().getPerson(id);
        PersonData d = PersonData.of(person);
        doc.getTree().updatePerson(person, new PersonData(givenName, d.surname(), d.sex(), d.birthDate(),
                d.birthPlace(), d.deceased(), d.deathDate(), d.deathPlace(), d.occupation(), d.notes(), false, false));
        doc.writeWorkingCopy();
    }

    @Test
    void editsGoToWorkingDirectoryUntilSaved() throws Exception {
        Path chronik = sampleChronik();
        byte[] saved = Files.readAllBytes(chronik);
        try (ChronikDocument doc = open(chronik, null)) {
            assertTrue(doc.getWorkingDirectory().startsWith(autosaveRoot));
            assertFalse(doc.isModified());

            rename(doc, "@I3@", "Karl-Heinz");

            assertTrue(doc.isModified());
            assertTrue(Files.readString(doc.getWorkingDirectory().resolve(ChronikArchive.XML_ENTRY))
                    .contains("Karl-Heinz /Müller/"));
            assertEquals(new String(saved, "ISO-8859-1"), new String(Files.readAllBytes(chronik), "ISO-8859-1"));

            doc.save();
            assertFalse(doc.isModified());
            assertFalse(Files.exists(chronik.resolveSibling("familie.chronik.saving")));
        }
        try (ChronikDocument reopened = open(chronik, null)) {
            assertEquals("Karl-Heinz", reopened.getTree().getPerson("@I3@").getGivenName());
            assertEquals(11, reopened.getTree().getPersons().size());
        }
    }

    @Test
    void closeRemovesWorkingDirectory() throws Exception {
        ChronikDocument doc = open(sampleChronik(), null);
        Path workingDir = doc.getWorkingDirectory();
        doc.close();
        assertFalse(Files.exists(workingDir));
    }

    @Test
    void saveAsWritesNewFileAndKeepsOriginal() throws Exception {
        Path original = sampleChronik();
        Path newFile = dir.resolve("neu.chronik");
        try (ChronikDocument doc = open(original, null)) {
            rename(doc, "@I2@", "Anna Maria");
            doc.saveAs(newFile);
            assertEquals(newFile.toAbsolutePath(), doc.getFile());

            // further saves go to the new file
            rename(doc, "@I3@", "Carl");
            doc.save();
        }
        try (ChronikDocument reopened = open(newFile, null)) {
            assertEquals("Anna Maria", reopened.getTree().getPerson("@I2@").getGivenName());
            assertEquals("Carl", reopened.getTree().getPerson("@I3@").getGivenName());
        }
        try (ChronikDocument reopened = open(original, null)) {
            assertEquals("Anna", reopened.getTree().getPerson("@I2@").getGivenName());
        }
    }

    @Test
    void unsavedChangesCanBeRecoveredAfterCrash() throws Exception {
        Path chronik = sampleChronik();
        ChronikDocument crashed = open(chronik, null);
        rename(crashed, "@I3@", "Karl-Heinz");
        crashed.closeLikeCrash();

        Optional<Autosave.Recovery> recovery = Autosave.find(autosaveRoot, chronik);
        assertTrue(recovery.isPresent());
        assertTrue(recovery.get().changedAt().isAfter(recovery.get().savedAt()));

        try (ChronikDocument restored = open(chronik, recovery.get())) {
            assertEquals("Karl-Heinz", restored.getTree().getPerson("@I3@").getGivenName());
            assertTrue(restored.isModified(), "restored state counts as unsaved");
            assertFalse(restored.getTree().canUndo());
            restored.save();
        }
        assertTrue(Autosave.find(autosaveRoot, chronik).isEmpty(), "cleaned up after saving and closing");
        try (ChronikDocument reopened = open(chronik, null)) {
            assertEquals("Karl-Heinz", reopened.getTree().getPerson("@I3@").getGivenName());
        }
    }

    @Test
    void discardedRecoveryIsDeleted() throws Exception {
        Path chronik = sampleChronik();
        ChronikDocument crashed = open(chronik, null);
        rename(crashed, "@I3@", "Karl-Heinz");
        crashed.closeLikeCrash();

        Autosave.discard(Autosave.find(autosaveRoot, chronik).orElseThrow());
        assertTrue(Autosave.find(autosaveRoot, chronik).isEmpty());
        try (ChronikDocument reopened = open(chronik, null)) {
            assertEquals("Karl", reopened.getTree().getPerson("@I3@").getGivenName());
        }
    }

    @Test
    void crashWithoutChangesOrOlderThanFileOffersNothing() throws Exception {
        Path chronik = sampleChronik();
        open(chronik, null).closeLikeCrash(); // no changes
        assertTrue(Autosave.find(autosaveRoot, chronik).isEmpty());

        ChronikDocument crashed = open(chronik, null);
        rename(crashed, "@I3@", "Karl-Heinz");
        crashed.closeLikeCrash();
        // the file was saved afterwards (e.g. with another program)
        Files.setLastModifiedTime(chronik, FileTime.from(Instant.now().plus(1, ChronoUnit.HOURS)));
        assertTrue(Autosave.find(autosaveRoot, chronik).isEmpty());
        try (var dirs = Files.list(autosaveRoot)) {
            assertEquals(0, dirs.count(), "stale backups are deleted");
        }
    }

    @Test
    @SuppressWarnings("try") // "first" only keeps the file locked
    void sameFileCannotBeOpenedTwice() throws Exception {
        Path chronik = sampleChronik();
        try (ChronikDocument first = open(chronik, null)) {
            IOException e = assertThrows(IOException.class, () -> open(chronik, null));
            assertTrue(e.getMessage().contains("bereits"));
        }
        open(chronik, null).close(); // possible again after closing
    }

    @Test
    void importedGedcomIsAutosavedToo() throws Exception {
        Path ged = dir.resolve("import.ged");
        Files.copy(Path.of("src/test/resources/familie-mueller.ged"), ged);
        Files.setLastModifiedTime(ged, FileTime.from(Instant.now().minus(1, ChronoUnit.HOURS)));
        ChronikDocument crashed = open(ged, null);
        rename(crashed, "@I3@", "Karl-Heinz");
        crashed.closeLikeCrash();

        Autosave.Recovery recovery = Autosave.find(autosaveRoot, ged).orElseThrow();
        try (ChronikDocument restored = open(ged, recovery)) {
            assertTrue(restored.isImported());
            assertEquals("Karl-Heinz", restored.getTree().getPerson("@I3@").getGivenName());
        }
    }
}
