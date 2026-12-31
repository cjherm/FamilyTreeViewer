package cjherm.familytreeviewer.model;

import cjherm.familytreeviewer.TestData;
import cjherm.familytreeviewer.chronicle.ChronicleArchive;
import cjherm.familytreeviewer.chronicle.ChronicleDocument;
import cjherm.familytreeviewer.ui.format.EditText;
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

    private ChronicleDocument open() throws Exception {
        Path ged = dir.resolve("familie.ged");
        TestData.copySample(ged);
        return ChronicleDocument.open(ged);
    }

    private Path image(String name) throws IOException {
        Path file = dir.resolve(name);
        Files.write(file, new byte[]{1, 2, 3, (byte) name.hashCode()});
        return file;
    }

    // --- Model ------------------------------------------------------------------

    @Test
    void tagReplacesExistingTagOfSamePerson() {
        MediaItem image = new MediaItem("media/a.jpg", null, List.of(MediaTag.withoutPosition("@I1@")));
        MediaItem tagged = image.withTag(new MediaTag("@I1@", 0.3, 0.4)).withTag(new MediaTag("@I2@", 0.6, 0.4));

        assertEquals(List.of(new MediaTag("@I1@", 0.3, 0.4), new MediaTag("@I2@", 0.6, 0.4)), tagged.tags());
        assertTrue(tagged.shows("@I2@"));
        assertFalse(tagged.shows("@I3@"));
    }

    @Test
    void tagPositionIsClampedAndMustBeComplete() {
        assertEquals(new MediaTag("@I1@", 1.0, 0.0), new MediaTag("@I1@", 1.7, -0.2));
        assertThrows(IllegalArgumentException.class, () -> new MediaTag("@I1@", 0.5, null));
    }

    @Test
    void imagesOfPersonIncludesTagsWithAndWithoutPosition() {
        ChronicleData data = new ChronicleData();
        data.addMediaItem(new MediaItem("media/a.jpg", null, List.of(new MediaTag("@I1@", 0.1, 0.1))));
        data.addOrLink(new MediaItem("media/b.jpg", null, List.of(MediaTag.withoutPosition("@I1@"))));
        data.addMediaItem(new MediaItem("media/c.jpg", null, List.of(new MediaTag("@I2@", 0.1, 0.1))));

        assertEquals(List.of("media/a.jpg", "media/b.jpg"),
                data.getMediaOf("@I1@").stream().map(MediaItem::file).toList());
    }

    // --- Import, undo ----------------------------------------------

    @Test
    void importCopiesImageIntoChronicle() throws Exception {
        try (ChronicleDocument doc = open()) {
            MediaItem image = doc.importImage(image("Hochzeit 1946.JPG"));

            assertEquals("Media/Photos/Hochzeit 1946.jpg", image.file());
            assertEquals("Hochzeit 1946", image.title());
            assertTrue(Files.exists(doc.resolveMedia(image)));
            assertTrue(doc.getData().isEmpty()); // only used through editMedia
            assertThrows(IOException.class, () -> doc.importImage(image("notiz.txt")));
        }
    }

    @Test
    void taggingIsUndoable() throws Exception {
        try (ChronicleDocument doc = open()) {
            FamilyTree tree = doc.getTree();
            MediaItem image = doc.importImage(image("a.png"));
            tree.editMedia(EditDescription.Media.added(1), d -> d.addMediaItem(image));
            MediaItem tagged = image.withTag(new MediaTag("@I1@", 0.5, 0.5));
            tree.editMedia(EditDescription.Media.ofPerson(EditDescription.MediaChange.TAG, "@I1@", tree.getPerson("@I1@"),
                    MediaType.IMAGE), d -> d.replaceMediaItem(tagged));

            assertEquals("„Heinrich Müller“ auf Bild markieren", EditText.of(tree.getUndoDescription()));
            assertEquals(1, tree.getChronicleData().getMediaOf("@I1@").size());
            assertTrue(tree.isModified());

            assertNull(tree.undo()); // does not concern a particular person
            assertTrue(tree.getChronicleData().getMediaOf("@I1@").isEmpty());
            assertNotNull(tree.getChronicleData().getMediaItem(image.file()));

            tree.undo();
            assertTrue(tree.getChronicleData().isEmpty());
            assertFalse(tree.isModified());

            tree.redo();
            tree.redo();
            assertEquals(List.of(tagged), tree.getChronicleData().getMediaItems());
        }
    }

    @Test
    void unchangedImageEditIsNotRecorded() throws Exception {
        try (ChronicleDocument doc = open()) {
            assertFalse(doc.getTree().editMedia(EditDescription.Media.added(0), d -> { }));
            assertFalse(doc.getTree().canUndo());
        }
    }

    @Test
    void personEditWithNewImagesIsOneUndoStep() throws Exception {
        try (ChronicleDocument doc = open()) {
            FamilyTree tree = doc.getTree();
            Person karl = tree.getPerson("@I3@");
            MediaItem image = doc.importImage(image("karl.jpg")).withTag(MediaTag.withoutPosition("@I3@"));

            tree.updatePerson(karl, PersonData.of(karl), Set.of(), d -> d.addMediaItem(image));

            assertEquals(List.of(image), tree.getChronicleData().getMediaOf("@I3@"));
            assertSame(karl, tree.undo());
            assertTrue(tree.getChronicleData().isEmpty());
            assertFalse(tree.canUndo());
        }
    }

    @Test
    void removingImageIsUndoable() throws Exception {
        try (ChronicleDocument doc = open()) {
            FamilyTree tree = doc.getTree();
            MediaItem image = doc.importImage(image("a.png")).withTag(new MediaTag("@I1@", 0.2, 0.2));
            tree.editMedia(EditDescription.Media.added(1), d -> d.addMediaItem(image));
            tree.editMedia(EditDescription.Media.of(EditDescription.MediaChange.REMOVE, MediaType.IMAGE), d -> d.removeMediaItem(image.file()));
            assertTrue(tree.getChronicleData().isEmpty());

            tree.undo();

            assertEquals(List.of(image), tree.getChronicleData().getMediaItems());
            assertTrue(Files.exists(doc.resolveMedia(image))); // file was kept
        }
    }

    // --- Saving ---------------------------------------------------------------

    @Test
    void savedChronicleContainsOnlyMediaStillInUse() throws Exception {
        Path chronicle = dir.resolve("familie.chronik");
        String kept;
        String removed;
        try (ChronicleDocument doc = open()) {
            FamilyTree tree = doc.getTree();
            MediaItem a = doc.importImage(image("a.png")).withTag(new MediaTag("@I1@", 0.3, 0.3));
            MediaItem b = doc.importImage(image("b.png"));
            tree.editMedia(EditDescription.Media.added(2), d -> {
                d.addMediaItem(a);
                d.addMediaItem(b);
            });
            tree.editMedia(EditDescription.Media.of(EditDescription.MediaChange.REMOVE, MediaType.IMAGE), d -> d.removeMediaItem(b.file()));
            doc.saveAs(chronicle);
            kept = a.file();
            removed = b.file();
        }
        try (ZipFile zip = new ZipFile(chronicle.toFile())) {
            assertNull(zip.getEntry(kept), "since format version 5 the media are next to the chronicle file");
        }
        assertTrue(Files.exists(dir.resolve(kept)));
        assertFalse(Files.exists(dir.resolve(removed)), "a medium no longer used is not copied");
        try (ChronicleDocument reopened = ChronicleDocument.open(chronicle)) {
            MediaItem image = reopened.getData().getMediaItem(kept);
            assertEquals(List.of(new MediaTag("@I1@", 0.3, 0.3)), image.tags());
            assertTrue(Files.exists(reopened.resolveMedia(image)));
        }
    }

    @Test
    void importedGedcomIsUnsavedUntilSavedAsChronicle() throws Exception {
        try (ChronicleDocument doc = open()) {
            assertTrue(doc.isImported());
            assertTrue(doc.isModified());
            assertThrows(IllegalStateException.class, doc::save);

            doc.saveAs(dir.resolve("familie.chronik"));
            assertFalse(doc.isImported());
            assertFalse(doc.isModified());
            assertTrue(ChronicleArchive.isArchive(doc.getFile()));
        }
    }

    @Test
    void rejectsImagePathOutsideWorkingDirectory() throws Exception {
        try (ChronicleDocument doc = open()) {
            assertThrows(IllegalArgumentException.class,
                    () -> doc.resolveMedia(new MediaItem("../../geheim.png", null, List.of())));
        }
    }

    @Test
    void addingAMediumAlreadyHereOnlyLinksNewPersons() {
        ChronicleData data = new ChronicleData();
        MediaTag spot = new MediaTag("@I1@", 0.1, 0.2);
        MediaItem film = new MediaItem("f.mp4", null, List.of()).withMoment("@I1@", new MediaMoment(5)).withMoment("@I2@", new MediaMoment(7)).withMoment("@I1@", new MediaMoment(2));
        assertEquals(List.of(2L, 5L), film.tags().get(0).times());
        assertTrue(film.withoutTime("@I2@", 7).shows("@I2@"), "without a moment still linked");
        MediaDetails details = new MediaDetails("1946", " Ulm ", " ");
        assertEquals(new MediaDetails("1946", "Ulm", null), details, "blank means not given");
        MediaItem described = new MediaItem("media/x.jpg", null, List.of(spot)).withDetails(details);
        assertEquals(details, described.withTitle("T").turned(1).withFile("y.jpg", 1L, "f").withoutTag(spot)
                .withTag(spot).details(), "every other change keeps the details");
        data.addMediaItem(new MediaItem("media/a.jpg", "Title", List.of(spot)));
        data.addOrLink(new MediaItem("media/a.jpg", "Other",
                List.of(MediaTag.withoutPosition("@I1@"), MediaTag.withoutPosition("@I2@"))));
        assertEquals(List.of(new MediaItem("media/a.jpg", "Title", List.of(spot, MediaTag.withoutPosition("@I2@")))),
                data.getMediaItems());
    }
}
