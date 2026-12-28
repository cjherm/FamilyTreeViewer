package cjherm.familytreeviewer.chronicle;

import cjherm.familytreeviewer.TestData;
import cjherm.familytreeviewer.model.ChroniclePreferences;
import cjherm.familytreeviewer.model.EditDescription;
import cjherm.familytreeviewer.model.Family;
import cjherm.familytreeviewer.model.FamilyTree;
import cjherm.familytreeviewer.model.ImportComparison;
import cjherm.familytreeviewer.model.MediaItem;
import cjherm.familytreeviewer.model.MediaStorage;
import cjherm.familytreeviewer.model.MediaTag;
import cjherm.familytreeviewer.model.NameDays;
import cjherm.familytreeviewer.model.Person;
import cjherm.familytreeviewer.model.Portrait;
import cjherm.familytreeviewer.problem.Problem;
import cjherm.familytreeviewer.problem.ProblemException;
import org.junit.jupiter.api.Test;
import org.junit.jupiter.api.io.TempDir;

import java.io.IOException;
import java.nio.charset.StandardCharsets;
import java.nio.file.Files;
import java.nio.file.Path;
import java.util.HashSet;
import java.util.List;
import java.util.Random;
import java.util.Set;
import java.util.stream.Collectors;
import java.util.zip.ZipEntry;
import java.util.zip.ZipOutputStream;

import static org.junit.jupiter.api.Assertions.assertArrayEquals;
import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertNotNull;
import static org.junit.jupiter.api.Assertions.assertNull;
import static org.junit.jupiter.api.Assertions.assertThrows;
import static org.junit.jupiter.api.Assertions.assertTrue;

/** "Import chronicle": the content of another chronicle or GEDCOM file added to the open one. */
class ImportChronicleTest {

    @TempDir
    Path dir;

    /** A saved chronicle with the sample family in its own folder. */
    private ChronicleDocument chronicle(String name) throws Exception {
        Path ged = dir.resolve(name + ".ged");
        TestData.copySample(ged);
        ChronicleDocument doc = ChronicleDocument.open(ged);
        doc.saveAs(dir.resolve(name).resolve(name + ".chronik"));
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

    private static FamilyTree.Imported importInto(ChronicleDocument doc, Path source) throws Exception {
        return importInto(doc, source, null);
    }

    private static FamilyTree.Imported importInto(ChronicleDocument doc, Path source, Set<String> persons)
            throws Exception {
        try (ChronicleDocument.ImportFile file = doc.readImport(source)) {
            ImportComparison same = file.compare(doc.getTree());
            // both have the sample family: here all of them count as different persons
            Set<String> all = same.other().getPersons().stream().map(Person::getId).collect(Collectors.toSet());
            ChronicleDocument.Import content = doc.prepareImport(file,
                    same.withNewPersons(all).select(persons, Set.of()), () -> false);
            return doc.getTree().importChronicle(content.name(), content.selection(), content.targets());
        }
    }

    /** A second chronicle "Andere" with a photo of Heinrich (@I1@), also his portrait. */
    private Path otherWithPhoto(Path photo) throws Exception {
        try (ChronicleDocument other = chronicle("Andere")) {
            MediaItem item = other.importMedia(photo);
            other.getTree().editMedia(EditDescription.Media.added(1), d -> {
                d.addMediaItem(item.withTag(new MediaTag("@I1@", 0.5, 0.3)));
                d.setPortrait(new Portrait("@I1@", item.file(), 0.5, 0.3, 0.5));
            });
            other.save();
            return other.getFile();
        }
    }

    private static void setMedia(FamilyTree tree, MediaStorage media) {
        tree.setPreferences(new ChroniclePreferences(true, NameDays.Calendar.POLISH, media), false);
    }

    @Test
    void aGedcomFileIsAddedWithNewIdentifiersAsOneUndoStep() throws Exception {
        Path ged = dir.resolve("import.ged");
        TestData.copySample(ged);
        try (ChronicleDocument doc = chronicle("Familie")) {
            FamilyTree tree = doc.getTree();
            String id = tree.getChronicleId();
            int persons = tree.getPersons().size();
            int families = tree.getFamilies().size();
            Set<Person> before = new HashSet<>(tree.getPersons());

            FamilyTree.Imported imported = importInto(doc, ged);
            assertEquals(persons, imported.persons());
            assertEquals(families, imported.families());
            assertEquals(2 * persons, tree.getPersons().size());
            assertEquals(2 * families, tree.getFamilies().size());
            assertEquals(id, tree.getChronicleId(), "the header of the imported file is left out");
            assertTrue(tree.isModified());

            // the imported families link only imported persons, the old ones are unchanged
            for (Family family : tree.getFamilies()) {
                Set<Person> members = new HashSet<>(family.getChildren());
                if (family.getHusband() != null) {
                    members.add(family.getHusband());
                }
                if (family.getWife() != null) {
                    members.add(family.getWife());
                }
                long old = members.stream().filter(before::contains).count();
                assertTrue(old == 0 || old == members.size(), "a family mixes old and imported persons");
            }
            Person heinrich = tree.getPerson("@I1@");
            assertEquals(heinrich.getFullName(), imported.first().getFullName());
            assertTrue(!before.contains(imported.first()), "the first imported person is a new one");
            assertEquals(heinrich.getSpouseFamilies().size(), imported.first().getSpouseFamilies().size());

            tree.undo();
            assertEquals(persons, tree.getPersons().size());
            assertEquals(families, tree.getFamilies().size());
            tree.redo();
            assertEquals(2 * persons, tree.getPersons().size());
        }
    }

    @Test
    void copiedMediaComeAlongWithTheirTagsAndPortraits() throws Exception {
        Path photo = file("Heinrich.jpg", 1, 2000);
        Path other = otherWithPhoto(photo);
        try (ChronicleDocument doc = chronicle("Familie")) {
            FamilyTree.Imported imported = importInto(doc, other);
            assertEquals(1, imported.media());
            MediaItem item = doc.getData().getMediaItems().get(0);
            assertEquals("Media/Photos/Heinrich.jpg", item.file());
            String heinrich = imported.first().getId();
            assertTrue(item.shows(heinrich));
            assertEquals(item.file(), doc.getData().getPortrait(heinrich).file());
            assertNull(doc.getData().getPortrait("@I1@"), "the own Heinrich keeps no portrait");

            doc.save();
            assertArrayEquals(Files.readAllBytes(photo),
                    Files.readAllBytes(doc.getFile().resolveSibling("Media/Photos/Heinrich.jpg")));
        }
    }

    @Test
    void linkedMediaStayWhereTheyAre() throws Exception {
        Path other = otherWithPhoto(file("Heinrich.jpg", 1, 2000));
        try (ChronicleDocument doc = chronicle("Familie")) {
            setMedia(doc.getTree(), MediaStorage.LINK);
            importInto(doc, other);
            MediaItem item = doc.getData().getMediaItems().get(0);
            assertEquals(other.resolveSibling("Media/Photos/Heinrich.jpg").toString(), item.file());
            assertTrue(Files.isRegularFile(doc.resolveMedia(item)));
        }
    }

    @Test
    void aFileTheChronicleHasAlreadyIsNotAddedTwice() throws Exception {
        Path photo = file("Heinrich.jpg", 1, 2000);
        Path other = otherWithPhoto(photo);
        try (ChronicleDocument doc = chronicle("Familie")) {
            MediaItem own = doc.importMedia(photo);
            doc.getTree().editMedia(EditDescription.Media.added(1),
                    d -> d.addMediaItem(own.withTag(MediaTag.withoutPosition("@I2@"))));
            FamilyTree.Imported imported = importInto(doc, other);
            assertEquals(1, doc.getData().getMediaItems().size());
            MediaItem item = doc.getData().getMediaItems().get(0);
            assertTrue(item.shows("@I2@"));
            assertTrue(item.shows(imported.first().getId()));
        }
    }

    @Test
    void mediaEmbeddedInAnOldChronicleAreCopiedEvenWhenLinking() throws Exception {
        Path old = dir.resolve("alt.chronik");
        String xml = "<chronik version=\"1\"><images><image file=\"media/a1b2.png\" title=\"Heinrich 1950\">"
                + "<tag person=\"@I1@\"/></image></images></chronik>";
        byte[] image = {(byte) 0x89, 'P', 'N', 'G', 1, 2, 3};
        try (ZipOutputStream zip = new ZipOutputStream(Files.newOutputStream(old))) {
            put(zip, "stammbaum.ged", Files.readAllBytes(TestData.SAMPLE));
            put(zip, "chronik.xml", xml.getBytes(StandardCharsets.UTF_8));
            put(zip, "media/a1b2.png", image);
        }
        try (ChronicleDocument doc = chronicle("Familie")) {
            setMedia(doc.getTree(), MediaStorage.LINK);
            FamilyTree.Imported imported = importInto(doc, old);
            MediaItem item = doc.getData().getMediaItems().get(0);
            assertEquals("Media/Photos/Heinrich 1950.png", item.file());
            assertTrue(item.shows(imported.first().getId()));
            assertArrayEquals(image, Files.readAllBytes(doc.resolveMedia(item)));
            assertTrue(Files.list(doc.getWorkingDirectory()).noneMatch(p -> p.getFileName().toString()
                    .startsWith("import-")), "the extracted file is cleaned up");
        }
    }

    @Test
    void aMissingMediaFileIsLinkedToWhereItShouldBe() throws Exception {
        Path other = otherWithPhoto(file("Heinrich.jpg", 1, 2000));
        Path photo = other.resolveSibling("Media/Photos/Heinrich.jpg");
        Files.delete(photo);
        try (ChronicleDocument doc = chronicle("Familie")) {
            importInto(doc, other);
            MediaItem item = doc.getData().getMediaItems().get(0);
            assertEquals(photo.toString(), item.file());
            assertNotNull(item.fingerprint(), "so the search can find it again");
            assertTrue(doc.isMissing(item));
        }
    }

    @Test
    void onlyChosenPersonsAndTheirMediaAreImported() throws Exception {
        Path other = otherWithPhoto(file("Heinrich.jpg", 1, 2000));
        try (ChronicleDocument doc = chronicle("Familie")) {
            int persons = doc.getTree().getPersons().size();
            FamilyTree.Imported imported = importInto(doc, other, Set.of("@I3@", "@I4@"));
            assertEquals(2, imported.persons());
            assertEquals(1, imported.families());
            assertEquals(0, imported.media());
            assertEquals(persons + 2, doc.getTree().getPersons().size());
            assertEquals(List.of(), imported.first().getParentFamilies());
            assertEquals(1, imported.first().getSpouseFamilies().size());
            assertTrue(Files.notExists(doc.getWorkingDirectory().resolve("Media")), "nothing copied for the others");
            doc.getTree().undo();
            assertEquals(persons, doc.getTree().getPersons().size());

            assertEquals(1, importInto(doc, other, Set.of("@I1@")).media());
        }
    }

    @Test
    void aFileWithoutPersonsIsRefused() throws Exception {
        Path empty = dir.resolve("leer.ged");
        Files.writeString(empty, "0 HEAD\n1 GEDC\n2 VERS 5.5.1\n1 CHAR UTF-8\n0 TRLR\n");
        try (ChronicleDocument doc = chronicle("Familie")) {
            ProblemException e = assertThrows(ProblemException.class, () -> doc.readImport(empty));
            assertEquals(Problem.IMPORT_NO_PERSONS, e.problem());
            assertEquals(List.of(), doc.getData().getMediaItems());
        }
    }

    private static void put(ZipOutputStream zip, String name, byte[] content) throws IOException {
        zip.putNextEntry(new ZipEntry(name));
        zip.write(content);
        zip.closeEntry();
    }
}
