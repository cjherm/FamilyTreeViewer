package cjherm.familytreeviewer.model;

import cjherm.familytreeviewer.chronik.ChronikArchive;
import cjherm.familytreeviewer.chronik.ChronikXml;
import cjherm.familytreeviewer.gedcom.GedcomNode;
import cjherm.familytreeviewer.gedcom.GedcomParser;
import cjherm.familytreeviewer.gedcom.GedcomWriter;
import org.junit.jupiter.api.Test;
import org.junit.jupiter.api.io.TempDir;

import java.io.ByteArrayInputStream;
import java.io.ByteArrayOutputStream;
import java.io.IOException;
import java.io.OutputStream;
import java.nio.charset.StandardCharsets;
import java.nio.file.Files;
import java.nio.file.Path;
import java.util.List;
import java.util.zip.ZipEntry;
import java.util.zip.ZipFile;
import java.util.zip.ZipOutputStream;

import static org.junit.jupiter.api.Assertions.assertArrayEquals;
import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertFalse;
import static org.junit.jupiter.api.Assertions.assertNotNull;
import static org.junit.jupiter.api.Assertions.assertNull;
import static org.junit.jupiter.api.Assertions.assertThrows;
import static org.junit.jupiter.api.Assertions.assertTrue;

class ChronikFormatTest {

    @TempDir
    Path dir;

    private static final byte[] FAKE_IMAGE = {(byte) 0x89, 'P', 'N', 'G', 1, 2, 3};

    private Path sampleGed() throws IOException {
        Path ged = dir.resolve("familie.ged");
        Files.copy(Path.of("src/test/resources/familie-mueller.ged"), ged);
        return ged;
    }

    /**
     * Builds a chronik in the old format (up to version 3) by hand: {@code stammbaum.ged} +
     * {@code chronik.xml} + an image of Heinrich.
     */
    private Path sampleChronik() throws IOException {
        Path chronik = dir.resolve("familie.chronik");
        String xml = "<chronik version=\"1\"><images><image file=\"media/heinrich.png\" title=\"Heinrich 1950\">"
                + "<tag person=\"@I1@\" x=\"0.5\" y=\"0.25\"/></image></images></chronik>";
        try (ZipOutputStream zip = new ZipOutputStream(Files.newOutputStream(chronik))) {
            put(zip, "stammbaum.ged", Files.readAllBytes(Path.of("src/test/resources/familie-mueller.ged")));
            put(zip, "chronik.xml", xml.getBytes(StandardCharsets.UTF_8));
            put(zip, "media/heinrich.png", FAKE_IMAGE);
        }
        return chronik;
    }

    private static void put(ZipOutputStream zip, String name, byte[] content) throws IOException {
        zip.putNextEntry(new ZipEntry(name));
        zip.write(content);
        zip.closeEntry();
    }

    @Test
    void xmlRoundTrip() throws Exception {
        ChronikData data = new ChronikData();
        data.addImage(new ChronikImage("media/a.jpg", "Hochzeit & Feier <1946>",
                List.of(new ImageTag("@I1@", 0.4213, 0.3102), ImageTag.withoutPosition("@I2@"))));
        data.addImage(new ChronikImage("media/b.jpg", null, List.of()));
        List<GedcomNode> records = new GedcomParser().parse(Path.of("src/test/resources/familie-mueller.ged"));
        GedcomNode note = new GedcomNode(0, "@N9@", "NOTE", " Zeile 1\nZeile 2\tmit Tab  und <&> \"Zeichen\" ");
        records.add(records.size() - 1, note);
        ByteArrayOutputStream out = new ByteArrayOutputStream();

        ChronikXml.write(records, data, out);
        ChronikXml.Content read = ChronikXml.read(new ByteArrayInputStream(out.toByteArray()));

        assertEquals(data, read.data());
        assertEquals(new GedcomWriter().format(records), new GedcomWriter().format(read.records()));
        assertTrue(out.toString(StandardCharsets.UTF_8).contains("<chronik version=\"4\">"));
    }

    @Test
    void controlCharactersNotAllowedInXmlAreDropped() throws Exception {
        List<GedcomNode> records = List.of(new GedcomNode(0, "@N1@", "NOTE", "a\u0001b\u0008c"));
        ByteArrayOutputStream out = new ByteArrayOutputStream();
        ChronikXml.write(records, new ChronikData(), out);
        ChronikXml.Content read = ChronikXml.read(new ByteArrayInputStream(out.toByteArray()));
        assertEquals("abc", read.records().get(0).getValue());
    }

    @Test
    void rejectsNewerFormatVersionAndDoctype() {
        assertThrows(IOException.class, () -> ChronikXml.read(new ByteArrayInputStream(
                "<chronik version=\"99\"/>".getBytes(StandardCharsets.UTF_8))));
        assertThrows(IOException.class, () -> ChronikXml.read(new ByteArrayInputStream(
                "<!DOCTYPE x [<!ENTITY e SYSTEM \"file:///c:/windows/win.ini\">]><chronik version=\"1\">&e;</chronik>"
                        .getBytes(StandardCharsets.UTF_8))));
    }

    @Test
    void opensChronikWithMedia() throws Exception {
        try (ChronikDocument doc = ChronikDocument.open(sampleChronik())) {
            assertEquals(ChronikDocument.Format.CHRONIK, doc.getFormat());
            assertEquals(11, doc.getTree().getPersons().size());
            assertEquals(List.of(new ChronikImage("media/heinrich.png", "Heinrich 1950",
                    List.of(new ImageTag("@I1@", 0.5, 0.25)))), doc.getData().getImagesOf("@I1@"));
            assertFalse(doc.isImported());
            assertFalse(doc.isModified());
        }
    }

    @Test
    void gedcomFileIsImported() throws Exception {
        try (ChronikDocument doc = ChronikDocument.open(sampleGed())) {
            assertEquals(ChronikDocument.Format.GEDCOM, doc.getFormat());
            assertTrue(doc.isImported());
            assertTrue(doc.getData().isEmpty());
        }
    }

    @Test
    void savingChronikKeepsEditsDataAndMedia() throws Exception {
        Path chronik = sampleChronik();
        try (ChronikDocument doc = ChronikDocument.open(chronik)) {
            Person karl = doc.getTree().getPerson("@I3@");
            PersonData d = PersonData.of(karl);
            doc.getTree().updatePerson(karl, new PersonData("Carl", d.surname(), d.sex(), d.birthDate(),
                    d.birthPlace(), d.deceased(), d.deathDate(), d.deathPlace(), d.occupation(), d.notes(),
                    false, false));
            doc.save();
        }
        try (ZipFile zip = new ZipFile(chronik.toFile())) {
            assertNull(zip.getEntry("stammbaum.ged"), "new format: the family tree is inside chronik.xml");
            String xml = new String(zip.getInputStream(zip.getEntry("chronik.xml")).readAllBytes(), StandardCharsets.UTF_8);
            assertTrue(xml.contains("<chronik version=\"4\">"));
            assertTrue(xml.contains("<stammbaum>"));
            assertArrayEquals(FAKE_IMAGE, zip.getInputStream(zip.getEntry("media/heinrich.png")).readAllBytes());
        }
        try (ChronikDocument reopened = ChronikDocument.open(chronik)) {
            assertEquals("Carl", reopened.getTree().getPerson("@I3@").getGivenName());
            assertEquals(1, reopened.getData().getImagesOf("@I1@").size());
        }
    }

    @Test
    void gedcomCanBeSavedAsChronik() throws Exception {
        Path ged = sampleGed();
        Path chronik = dir.resolve("neu.chronik");
        try (ChronikDocument doc = ChronikDocument.open(ged)) {
            doc.saveAs(chronik);
            assertEquals(ChronikDocument.Format.CHRONIK, doc.getFormat());
            assertEquals(chronik.toAbsolutePath(), doc.getFile());
            assertFalse(doc.isImported());
        }
        assertTrue(ChronikArchive.isArchive(chronik));
        assertFalse(ChronikArchive.isArchive(ged));
        try (ChronikDocument reopened = ChronikDocument.open(chronik)) {
            assertEquals(11, reopened.getTree().getPersons().size());
        }
    }

    @Test
    void rejectsArchiveEntriesOutsideTargetDirectory() throws Exception {
        Path evil = dir.resolve("evil.chronik");
        try (ZipOutputStream zip = new ZipOutputStream(Files.newOutputStream(evil))) {
            put(zip, "stammbaum.ged", "0 HEAD\n0 TRLR\n".getBytes(StandardCharsets.UTF_8));
            put(zip, "../ausserhalb.txt", "x".getBytes(StandardCharsets.UTF_8));
        }
        assertThrows(IOException.class, () -> ChronikDocument.open(evil));
        assertFalse(Files.exists(dir.getParent().resolve("ausserhalb.txt")));
    }

    @Test
    void rejectsArchiveWithoutFamilyTree() throws Exception {
        Path broken = dir.resolve("leer.chronik");
        try (OutputStream out = Files.newOutputStream(broken); ZipOutputStream zip = new ZipOutputStream(out)) {
            put(zip, "chronik.xml", "<chronik version=\"1\"/>".getBytes(StandardCharsets.UTF_8));
        }
        IOException e = assertThrows(IOException.class, () -> ChronikDocument.open(broken));
        assertTrue(e.getMessage().contains("Stammbaum"));
    }
}
