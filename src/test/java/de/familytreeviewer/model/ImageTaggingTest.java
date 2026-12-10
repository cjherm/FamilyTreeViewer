package de.familytreeviewer.model;

import de.familytreeviewer.chronik.ChronikArchive;
import org.junit.jupiter.api.Test;
import org.junit.jupiter.api.io.TempDir;

import java.io.IOException;
import java.nio.file.Files;
import java.nio.file.Path;
import java.util.List;
import java.util.Set;
import java.util.zip.ZipFile;

import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertFalse;
import static org.junit.jupiter.api.Assertions.assertNotNull;
import static org.junit.jupiter.api.Assertions.assertNull;
import static org.junit.jupiter.api.Assertions.assertSame;
import static org.junit.jupiter.api.Assertions.assertThrows;
import static org.junit.jupiter.api.Assertions.assertTrue;

class ImageTaggingTest {

    @TempDir
    Path dir;

    private ChronikDocument open() throws Exception {
        Path ged = dir.resolve("familie.ged");
        Files.copy(Path.of("src/test/resources/familie-mueller.ged"), ged);
        return ChronikDocument.open(ged);
    }

    private Path image(String name) throws IOException {
        Path file = dir.resolve(name);
        Files.write(file, new byte[]{1, 2, 3, (byte) name.hashCode()});
        return file;
    }

    // --- Modell ------------------------------------------------------------------

    @Test
    void tagReplacesExistingTagOfSamePerson() {
        ChronikImage image = new ChronikImage("media/a.jpg", null, List.of(ImageTag.withoutPosition("@I1@")));
        ChronikImage tagged = image.withTag(new ImageTag("@I1@", 0.3, 0.4)).withTag(new ImageTag("@I2@", 0.6, 0.4));

        assertEquals(List.of(new ImageTag("@I1@", 0.3, 0.4), new ImageTag("@I2@", 0.6, 0.4)), tagged.tags());
        assertTrue(tagged.shows("@I2@"));
        assertFalse(tagged.shows("@I3@"));
    }

    @Test
    void tagPositionIsClampedAndMustBeComplete() {
        assertEquals(new ImageTag("@I1@", 1.0, 0.0), new ImageTag("@I1@", 1.7, -0.2));
        assertThrows(IllegalArgumentException.class, () -> new ImageTag("@I1@", 0.5, null));
    }

    @Test
    void imagesOfPersonIncludesTagsWithAndWithoutPosition() {
        ChronikData data = new ChronikData();
        data.addImage(new ChronikImage("media/a.jpg", null, List.of(new ImageTag("@I1@", 0.1, 0.1))));
        data.addImage(new ChronikImage("media/b.jpg", null, List.of(ImageTag.withoutPosition("@I1@"))));
        data.addImage(new ChronikImage("media/c.jpg", null, List.of(new ImageTag("@I2@", 0.1, 0.1))));

        assertEquals(List.of("media/a.jpg", "media/b.jpg"),
                data.getImagesOf("@I1@").stream().map(ChronikImage::file).toList());
    }

    // --- Importieren, Rückgängig ----------------------------------------------

    @Test
    void importCopiesImageIntoChronik() throws Exception {
        try (ChronikDocument doc = open()) {
            ChronikImage image = doc.importImage(image("Hochzeit 1946.JPG"));

            assertTrue(image.file().startsWith("media/"));
            assertTrue(image.file().endsWith(".jpg"));
            assertEquals("Hochzeit 1946", image.title());
            assertTrue(Files.exists(doc.resolveImage(image)));
            assertTrue(doc.getData().isEmpty()); // erst durch editImages verwendet
            assertThrows(IOException.class, () -> doc.importImage(image("notiz.txt")));
        }
    }

    @Test
    void taggingIsUndoable() throws Exception {
        try (ChronikDocument doc = open()) {
            FamilyTree tree = doc.getTree();
            ChronikImage image = doc.importImage(image("a.png"));
            tree.editImages("Bild hinzufügen", d -> d.addImage(image));
            ChronikImage tagged = image.withTag(new ImageTag("@I1@", 0.5, 0.5));
            tree.editImages("„Heinrich Müller“ auf Bild markieren", d -> d.replaceImage(tagged));

            assertEquals("„Heinrich Müller“ auf Bild markieren", tree.getUndoDescription());
            assertEquals(1, tree.getChronikData().getImagesOf("@I1@").size());
            assertTrue(tree.isModified());

            assertNull(tree.undo()); // betrifft keine bestimmte Person
            assertTrue(tree.getChronikData().getImagesOf("@I1@").isEmpty());
            assertNotNull(tree.getChronikData().getImage(image.file()));

            tree.undo();
            assertTrue(tree.getChronikData().isEmpty());
            assertFalse(tree.isModified());

            tree.redo();
            tree.redo();
            assertEquals(List.of(tagged), tree.getChronikData().getImages());
        }
    }

    @Test
    void unchangedImageEditIsNotRecorded() throws Exception {
        try (ChronikDocument doc = open()) {
            assertFalse(doc.getTree().editImages("nichts", d -> { }));
            assertFalse(doc.getTree().canUndo());
        }
    }

    @Test
    void personEditWithNewImagesIsOneUndoStep() throws Exception {
        try (ChronikDocument doc = open()) {
            FamilyTree tree = doc.getTree();
            Person karl = tree.getPerson("@I3@");
            ChronikImage image = doc.importImage(image("karl.jpg")).withTag(ImageTag.withoutPosition("@I3@"));

            tree.updatePerson(karl, PersonData.of(karl), Set.of(), d -> d.addImage(image));

            assertEquals(List.of(image), tree.getChronikData().getImagesOf("@I3@"));
            assertSame(karl, tree.undo());
            assertTrue(tree.getChronikData().isEmpty());
            assertFalse(tree.canUndo());
        }
    }

    @Test
    void removingImageIsUndoable() throws Exception {
        try (ChronikDocument doc = open()) {
            FamilyTree tree = doc.getTree();
            ChronikImage image = doc.importImage(image("a.png")).withTag(new ImageTag("@I1@", 0.2, 0.2));
            tree.editImages("Bild hinzufügen", d -> d.addImage(image));
            tree.editImages("Bild entfernen", d -> d.removeImage(image.file()));
            assertTrue(tree.getChronikData().isEmpty());

            tree.undo();

            assertEquals(List.of(image), tree.getChronikData().getImages());
            assertTrue(Files.exists(doc.resolveImage(image))); // Datei blieb erhalten
        }
    }

    // --- Speichern ---------------------------------------------------------------

    @Test
    void savedChronikContainsOnlyImagesStillInUse() throws Exception {
        Path chronik = dir.resolve("familie.chronik");
        String kept;
        String removed;
        try (ChronikDocument doc = open()) {
            FamilyTree tree = doc.getTree();
            ChronikImage a = doc.importImage(image("a.png")).withTag(new ImageTag("@I1@", 0.3, 0.3));
            ChronikImage b = doc.importImage(image("b.png"));
            tree.editImages("Bilder hinzufügen", d -> {
                d.addImage(a);
                d.addImage(b);
            });
            tree.editImages("Bild entfernen", d -> d.removeImage(b.file()));
            doc.saveAs(chronik);
            kept = a.file();
            removed = b.file();
        }
        try (ZipFile zip = new ZipFile(chronik.toFile())) {
            assertNotNull(zip.getEntry(kept));
            assertNull(zip.getEntry(removed));
        }
        try (ChronikDocument reopened = ChronikDocument.open(chronik)) {
            ChronikImage image = reopened.getData().getImage(kept);
            assertEquals(List.of(new ImageTag("@I1@", 0.3, 0.3)), image.tags());
            assertTrue(Files.exists(reopened.resolveImage(image)));
        }
    }

    @Test
    void importedGedcomIsUnsavedUntilSavedAsChronik() throws Exception {
        try (ChronikDocument doc = open()) {
            assertTrue(doc.isImported());
            assertTrue(doc.isModified());
            assertThrows(IllegalStateException.class, doc::save);

            doc.saveAs(dir.resolve("familie.chronik"));
            assertFalse(doc.isImported());
            assertFalse(doc.isModified());
            assertTrue(ChronikArchive.isArchive(doc.getFile()));
        }
    }

    @Test
    void rejectsImagePathOutsideWorkingDirectory() throws Exception {
        try (ChronikDocument doc = open()) {
            assertThrows(IllegalArgumentException.class,
                    () -> doc.resolveImage(new ChronikImage("../../geheim.png", null, List.of())));
        }
    }
}
