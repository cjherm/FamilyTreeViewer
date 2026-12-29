package cjherm.familytreeviewer.chronicle;

import cjherm.familytreeviewer.TestData;
import cjherm.familytreeviewer.model.EditDescription;
import cjherm.familytreeviewer.model.FamilyTree;
import cjherm.familytreeviewer.model.MediaItem;
import cjherm.familytreeviewer.model.MediaStorage;
import cjherm.familytreeviewer.model.MediaType;
import cjherm.familytreeviewer.problem.Problem;
import cjherm.familytreeviewer.problem.ProblemException;
import org.junit.jupiter.api.Test;
import org.junit.jupiter.api.io.TempDir;

import java.io.IOException;
import java.nio.file.Files;
import java.nio.file.Path;
import java.util.List;
import java.util.Map;
import java.util.Random;

import static org.junit.jupiter.api.Assertions.assertArrayEquals;
import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertFalse;
import static org.junit.jupiter.api.Assertions.assertNotEquals;
import static org.junit.jupiter.api.Assertions.assertThrows;
import static org.junit.jupiter.api.Assertions.assertTrue;

/** The media folder next to a chronicle (format version 5). */
class MediaFolderTest {

    @TempDir
    Path dir;

    private Path chronicle() {
        return dir.resolve("Familie").resolve("Familie.chronik");
    }

    /** A saved chronicle in its own folder. */
    private ChronicleDocument open() throws Exception {
        Path ged = dir.resolve("familie.ged");
        TestData.copySample(ged);
        ChronicleDocument doc = ChronicleDocument.open(ged);
        doc.saveAs(chronicle());
        return doc;
    }

    private Path file(String name, int seed, int size) throws IOException {
        byte[] bytes = new byte[size];
        new Random(seed).nextBytes(bytes);
        Path source = dir.resolve("quelle").resolve(name);
        Files.createDirectories(source.getParent());
        Files.write(source, bytes);
        return source;
    }

    private static void add(FamilyTree tree, MediaItem item) {
        tree.editMedia(EditDescription.Media.added(1), d -> d.addMediaItem(item));
    }

    private static void remove(FamilyTree tree, MediaItem item) {
        tree.editMedia(EditDescription.Media.of(EditDescription.MediaChange.REMOVE, item.type()),
                d -> d.removeMediaItem(item.file()));
    }

    @Test
    void aFileAlreadyHereIsFoundUnderAnotherName() throws Exception {
        try (ChronicleDocument doc = open()) {
            MediaItem photo = doc.importMedia(file("Oma.jpg", 1, 300_000));
            Path renamed = file("IMG_0001.jpg", 1, 300_000);
            assertTrue(doc.findSame(renamed, List.of()).isEmpty());
            assertEquals(photo, doc.findSame(renamed, List.of(photo)).orElseThrow(), "chosen together");
            add(doc.getTree(), photo.withTitle("Grandma"));
            assertEquals("Grandma", doc.findSame(renamed, List.of()).orElseThrow().title());
            assertTrue(doc.findSame(file("Opa.jpg", 2, 300_000), List.of()).isEmpty(), "same size only");
        }
    }

    @Test
    void copiedMediaGoIntoTheMediaFolderWhenSaving() throws Exception {
        Path source = file("Oma.JPG", 1, 1000);
        try (ChronicleDocument doc = open()) {
            MediaItem photo = doc.importMedia(source);
            MediaItem video = doc.importMedia(file("Feier.mp4", 2, 300_000));
            assertEquals("Media/Photos/Oma.jpg", photo.file());
            assertEquals("Media/Videos/Feier.mp4", video.file());
            assertEquals(1000L, photo.size());
            add(doc.getTree(), photo);
            add(doc.getTree(), video);
            Path inFolder = chronicle().resolveSibling("Media/Photos/Oma.jpg");
            assertFalse(Files.exists(inFolder), "only when saving");

            doc.save();
            assertArrayEquals(Files.readAllBytes(source), Files.readAllBytes(inFolder));
            assertEquals(inFolder.toAbsolutePath(), doc.resolveMedia(photo));
            assertFalse(Files.exists(doc.getWorkingDirectory().resolve(photo.file())), "no second copy");
            assertTrue(Files.exists(chronicle().resolveSibling("Media/Videos/Feier.mp4")));
        }
        assertTrue(Files.exists(source), "the original stays");
    }

    @Test
    void aTakenNameGetsANumber() throws Exception {
        try (ChronicleDocument doc = open()) {
            MediaItem first = doc.importMedia(file("Bild.png", 1, 10));
            add(doc.getTree(), first);
            doc.save();
            MediaItem second = doc.importMedia(file("Bild.png", 2, 10));
            assertEquals("Media/Photos/Bild_2.png", second.file());
            MediaItem third = doc.importMedia(file("BILD.png", 3, 10));
            assertEquals("Media/Photos/BILD_3.png", third.file(), "Windows ignores case");
        }
    }

    @Test
    void aRemovedMediumLeavesTheFolderAndComesBackWithUndo() throws Exception {
        try (ChronicleDocument doc = open()) {
            FamilyTree tree = doc.getTree();
            MediaItem photo = doc.importMedia(file("Oma.jpg", 1, 100));
            add(tree, photo);
            doc.save();
            Path inFolder = chronicle().resolveSibling("Media/Photos/Oma.jpg");

            remove(tree, photo);
            doc.save();
            assertFalse(Files.exists(inFolder));
            assertFalse(Files.exists(chronicle().resolveSibling("Media")), "empty folders are removed");

            tree.undo();
            assertTrue(Files.exists(doc.resolveMedia(photo)), "kept in the working directory for undo");
            doc.save();
            assertTrue(Files.exists(inFolder));
        }
    }

    @Test
    void ownFilesInTheMediaFolderAreNeverTouched() throws Exception {
        Path own = chronicle().resolveSibling("Media/Photos/eigenes.jpg");
        try (ChronicleDocument doc = open()) {
            Files.createDirectories(own.getParent());
            Files.writeString(own, "mein Bild");
            MediaItem photo = doc.importMedia(file("eigenes.jpg", 1, 100));
            assertEquals("Media/Photos/eigenes_2.jpg", photo.file(), "a name taken by an own file is avoided");
            add(doc.getTree(), photo);
            doc.save();
            remove(doc.getTree(), photo);
            doc.save();
        }
        assertEquals("mein Bild", Files.readString(own));
    }

    @Test
    void aLinkedMediumStaysWhereItIs() throws Exception {
        Path source = file("Opa.png", 1, 100);
        try (ChronicleDocument doc = open()) {
            MediaItem photo = doc.importMedia(source, MediaStorage.LINK);
            assertEquals(source.toAbsolutePath().normalize().toString(), photo.file());
            assertEquals(source.toAbsolutePath().normalize(), doc.resolveMedia(photo));
            add(doc.getTree(), photo);
            ProblemException twice = assertThrows(ProblemException.class,
                    () -> doc.importMedia(source, MediaStorage.LINK));
            assertEquals(Problem.MEDIA_ALREADY_ADDED, twice.problem());
            doc.save();
        }
        assertFalse(Files.exists(chronicle().resolveSibling("Media")));
        try (ChronicleDocument reopened = ChronicleDocument.open(chronicle())) {
            MediaItem photo = reopened.getData().getMediaItems().get(0);
            assertEquals(source.toAbsolutePath().normalize(), reopened.resolveMedia(photo));
            assertEquals(100L, photo.size());
        }
    }

    @Test
    void movingTheChronicleTakesItsMediaAlong() throws Exception {
        Path target = dir.resolve("Neu").resolve("Neu.chronik");
        try (ChronicleDocument doc = open()) {
            MediaItem photo = doc.importMedia(file("Oma.jpg", 1, 100));
            add(doc.getTree(), photo);
            doc.save();
            assertTrue(doc.moveTo(target));
            assertTrue(Files.exists(target.resolveSibling("Media/Photos/Oma.jpg")));
            assertFalse(Files.exists(dir.resolve("Familie")), "the old folder is gone completely");
            assertEquals(target.resolveSibling("Media/Photos/Oma.jpg").toAbsolutePath(), doc.resolveMedia(photo));
        }
    }

    @Test
    void aCopyKeepsTheOldChronicleWithItsMedia() throws Exception {
        Path target = dir.resolve("Kopie").resolve("Kopie.chronik");
        try (ChronicleDocument doc = open()) {
            MediaItem photo = doc.importMedia(file("Oma.jpg", 1, 100));
            add(doc.getTree(), photo);
            doc.save();
            doc.saveAs(target);
        }
        assertTrue(Files.exists(chronicle().resolveSibling("Media/Photos/Oma.jpg")));
        assertTrue(Files.exists(target.resolveSibling("Media/Photos/Oma.jpg")));
    }

    @Test
    void anotherFileOfTheSameNameStopsSavingWithoutLoss() throws Exception {
        try (ChronicleDocument doc = open()) {
            MediaItem photo = doc.importMedia(file("Oma.jpg", 1, 100));
            add(doc.getTree(), photo);
            Path other = chronicle().resolveSibling("Media/Photos/Oma.jpg");
            Files.createDirectories(other.getParent());
            Files.writeString(other, "etwas anderes"); // put there after the medium was added
            ProblemException e = assertThrows(ProblemException.class, doc::save);
            assertEquals(Problem.MEDIA_NAME_TAKEN, e.problem());
            assertEquals("etwas anderes", Files.readString(other));
            assertTrue(Files.exists(doc.resolveMedia(photo)));
            assertTrue(doc.isModified());
        }
    }

    @Test
    void aMissingCopiedFileIsPutBackInItsPlace() throws Exception {
        Path source = file("Oma.jpg", 1, 100);
        try (ChronicleDocument doc = open()) {
            MediaItem photo = doc.importMedia(source);
            add(doc.getTree(), photo);
            doc.save();
            Path inFolder = chronicle().resolveSibling("Media/Photos/Oma.jpg");
            Files.delete(inFolder);
            assertTrue(doc.isMissing(photo));

            MediaItem restored = doc.restoreMedia(photo, source);
            assertEquals(photo, restored, "same place, size and fingerprint: nothing to store");
            assertFalse(doc.isMissing(photo));
            assertTrue(Files.exists(inFolder));
            assertFalse(doc.isModified());
        }
    }

    @Test
    void aMissingLinkedFileGetsItsNewPlace() throws Exception {
        Path source = file("Opa.png", 1, 100);
        try (ChronicleDocument doc = open()) {
            MediaItem photo = doc.importMedia(source, MediaStorage.LINK);
            add(doc.getTree(), photo);
            Path moved = dir.resolve("woanders").resolve("Opa umbenannt.png");
            Files.createDirectories(moved.getParent());
            Files.move(source, moved);
            assertTrue(doc.isMissing(photo));

            MediaItem restored = doc.restoreMedia(photo, moved);
            assertEquals(moved.toAbsolutePath().normalize().toString(), restored.file());
            assertEquals(photo.fingerprint(), restored.fingerprint());
            assertFalse(doc.isMissing(restored));
        }
    }

    @Test
    void theSearchFindsMissingFilesByContentInSubfolders() throws Exception {
        Path a = file("a.jpg", 1, 5000);
        Path b = file("b.mp4", 2, 200_000);
        Path c = file("c.mp3", 3, 300);
        try (ChronicleDocument doc = open()) {
            MediaItem photo = doc.importMedia(a, MediaStorage.LINK);
            MediaItem video = doc.importMedia(b, MediaStorage.LINK);
            MediaItem audio = doc.importMedia(c, MediaStorage.LINK);
            Path folder = dir.resolve("Archiv");
            Files.createDirectories(folder.resolve("2026").resolve("Sommer"));
            Files.move(a, folder.resolve("2026").resolve("Sommer").resolve("umbenannt.jpg"));
            Files.move(b, folder.resolve("b.mp4"));
            Files.delete(c);
            Files.write(folder.resolve("c.mp3"), new byte[300]); // same name and size, other content
            Files.write(folder.resolve("anderes.jpg"), new byte[5000]); // same size as a, other content

            Map<String, Path> found = MediaSearch.search(folder, List.of(photo, video, audio), () -> false);
            assertEquals(folder.resolve("2026").resolve("Sommer").resolve("umbenannt.jpg"), found.get(photo.file()));
            assertEquals(folder.resolve("b.mp4"), found.get(video.file()));
            assertFalse(found.containsKey(audio.file()), "a file with other content is not the medium's");
            assertTrue(MediaSearch.search(folder, List.of(photo), () -> true).isEmpty(), "cancelled");
        }
    }

    @Test
    void mediaOfUnknownSizeAreFoundByName() throws Exception {
        Path folder = dir.resolve("Archiv");
        Files.createDirectories(folder.resolve("x"));
        Files.writeString(folder.resolve("x").resolve("HOCHZEIT.JPG"), "bild");
        MediaItem old = new MediaItem("Media/Photos/Hochzeit.jpg", null, List.of());
        assertEquals(folder.resolve("x").resolve("HOCHZEIT.JPG"),
                MediaSearch.search(folder, List.of(old), () -> false).get(old.file()));
    }

    @Test
    void theFingerprintRecognisesAFileEvenRenamed() throws Exception {
        MediaFiles.Info a = MediaFiles.info(file("a.mp4", 1, 500_000));
        MediaFiles.Info renamed = MediaFiles.info(file("umbenannt.mp4", 1, 500_000));
        MediaFiles.Info other = MediaFiles.info(file("b.mp4", 2, 500_000));
        MediaFiles.Info small = MediaFiles.info(file("c.png", 3, 0));
        assertEquals(a, renamed);
        assertNotEquals(a.fingerprint(), other.fingerprint());
        assertEquals(500_000, a.size());
        assertEquals(32, small.fingerprint().length());
    }

    @Test
    void namesInTheMediaFolderAreValidOnWindows() {
        assertEquals("Media/Audio/a_b.mp3", MediaFiles.freePath(MediaType.AUDIO, "a:b", ".MP3", p -> false));
        assertEquals("Media/Photos/medium_CON.jpg", MediaFiles.freePath(MediaType.IMAGE, "CON", ".jpg", p -> false));
        assertEquals("Media/Photos/medium.jpg", MediaFiles.freePath(MediaType.IMAGE, " .. ", ".jpg", p -> false));
        assertEquals(80 + "Media/Photos/".length() + 4,
                MediaFiles.freePath(MediaType.IMAGE, "x".repeat(200), ".jpg", p -> false).length());
    }
}
