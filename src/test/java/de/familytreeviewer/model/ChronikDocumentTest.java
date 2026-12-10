package de.familytreeviewer.model;

import org.junit.jupiter.api.Test;
import org.junit.jupiter.api.io.TempDir;

import java.nio.file.Files;
import java.nio.file.Path;

import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertFalse;
import static org.junit.jupiter.api.Assertions.assertNotEquals;
import static org.junit.jupiter.api.Assertions.assertTrue;

class ChronikDocumentTest {

    @TempDir
    Path dir;

    private Path copySample() throws Exception {
        Path file = dir.resolve("familie.ged");
        Files.copy(Path.of("src/test/resources/familie-mueller.ged"), file);
        return file;
    }

    private static PersonData renamed(Person person, String givenName) {
        PersonData d = PersonData.of(person);
        return new PersonData(givenName, d.surname(), d.sex(), d.birthDate(), d.birthPlace(),
                d.deceased(), d.deathDate(), d.deathPlace(), d.occupation(), d.notes(), false, false);
    }

    @Test
    void editsGoToWorkingCopyUntilSaved() throws Exception {
        Path original = copySample();
        String originalContent = Files.readString(original);

        try (ChronikDocument file = ChronikDocument.open(original)) {
            assertNotEquals(original, file.getWorkingCopy());
            assertTrue(Files.exists(file.getWorkingCopy()));
            assertFalse(file.isModified());

            Person karl = file.getTree().getPerson("@I3@");
            file.getTree().updatePerson(karl, renamed(karl, "Karl-Heinz"));
            file.writeWorkingCopy();

            assertTrue(file.isModified());
            assertTrue(Files.readString(file.getWorkingCopy()).contains("Karl-Heinz /Müller/"));
            assertEquals(originalContent, Files.readString(original));

            file.save();

            assertFalse(file.isModified());
            assertTrue(Files.readString(original).contains("Karl-Heinz /Müller/"));
            assertFalse(Files.exists(original.resolveSibling("familie.ged.saving")));
        }
    }

    @Test
    void savedFileCanBeReopened() throws Exception {
        Path original = copySample();
        try (ChronikDocument file = ChronikDocument.open(original)) {
            Person lena = file.getTree().getPerson("@I11@");
            file.getTree().updatePerson(lena, renamed(lena, "Lena Sophie"));
            file.save();
        }
        try (ChronikDocument reopened = ChronikDocument.open(original)) {
            assertEquals("Lena Sophie", reopened.getTree().getPerson("@I11@").getGivenName());
            assertEquals(11, reopened.getTree().getPersons().size());
        }
    }

    @Test
    void closeRemovesWorkingCopy() throws Exception {
        ChronikDocument file = ChronikDocument.open(copySample());
        Path workingDir = file.getWorkingCopy().getParent();
        file.close();
        assertFalse(Files.exists(workingDir));
    }

    @Test
    void saveAsWritesNewFileAndKeepsOriginal() throws Exception {
        Path original = copySample();
        String originalContent = Files.readString(original);
        Path newFile = dir.resolve("neu.ged");

        try (ChronikDocument file = ChronikDocument.open(original)) {
            Person anna = file.getTree().getPerson("@I2@");
            file.getTree().updatePerson(anna, renamed(anna, "Anna Maria"));
            file.saveAs(newFile, ChronikDocument.Format.GEDCOM);

            assertFalse(file.isModified());
            assertEquals(newFile.toAbsolutePath(), file.getFile());
            assertEquals(originalContent, Files.readString(original));
            assertTrue(Files.readString(newFile).contains("Anna Maria /Schmidt/"));

            // Weiteres Speichern geht in die neue Datei
            Person karl = file.getTree().getPerson("@I3@");
            file.getTree().updatePerson(karl, renamed(karl, "Carl"));
            file.save();
            assertTrue(Files.readString(newFile).contains("Carl /Müller/"));
            assertEquals(originalContent, Files.readString(original));
        }
    }
}
