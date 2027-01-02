package cjherm.familytreeviewer.chronicle;

import cjherm.familytreeviewer.TestData;
import cjherm.familytreeviewer.gedcom.GedcomNode;
import cjherm.familytreeviewer.gedcom.GedcomWriter;
import cjherm.familytreeviewer.model.ChronicleData;
import cjherm.familytreeviewer.model.Coordinates;
import cjherm.familytreeviewer.model.MediaDetails;
import cjherm.familytreeviewer.model.MediaItem;
import cjherm.familytreeviewer.model.MediaMoment;
import cjherm.familytreeviewer.model.MediaTag;
import cjherm.familytreeviewer.model.Person;
import cjherm.familytreeviewer.model.PersonData;
import cjherm.familytreeviewer.ui.common.ErrorText;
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

class ChronicleFormatTest {

    @TempDir
    Path dir;

    private static final byte[] FAKE_IMAGE = {(byte) 0x89, 'P', 'N', 'G', 1, 2, 3};

    private Path sampleGed() throws IOException {
        Path ged = dir.resolve("familie.ged");
        TestData.copySample(ged);
        return ged;
    }

    /**
     * Builds a chronicle in the old format (up to version 3) by hand: {@code stammbaum.ged} +
     * {@code chronik.xml} + an image of Heinrich.
     */
    private Path sampleChronicle() throws IOException {
        Path chronicle = dir.resolve("familie.chronik");
        String xml = "<chronik version=\"1\"><images><image file=\"media/heinrich.png\" title=\"Heinrich 1950\">"
                + "<tag person=\"@I1@\" x=\"0.5\" y=\"0.25\"/></image></images></chronik>";
        try (ZipOutputStream zip = new ZipOutputStream(Files.newOutputStream(chronicle))) {
            put(zip, "stammbaum.ged", Files.readAllBytes(TestData.SAMPLE));
            put(zip, "chronik.xml", xml.getBytes(StandardCharsets.UTF_8));
            put(zip, "media/heinrich.png", FAKE_IMAGE);
        }
        return chronicle;
    }

    private static void put(ZipOutputStream zip, String name, byte[] content) throws IOException {
        zip.putNextEntry(new ZipEntry(name));
        zip.write(content);
        zip.closeEntry();
    }

    @Test
    void xmlRoundTrip() throws Exception {
        ChronicleData data = new ChronicleData();
        data.addMediaItem(new MediaItem("media/a.jpg", "Hochzeit & Feier <1946>",
                List.of(new MediaTag("@I1@", 0.4213, 0.3102), MediaTag.withoutPosition("@I2@"))));
        data.addMediaItem(new MediaItem("C:\\Fotos\\b.jpg", null, List.of(), 1234L, "0123456789abcdef"));
        List<GedcomNode> records = TestData.sampleRecords();
        GedcomNode note = new GedcomNode(0, "@N9@", "NOTE", " Zeile 1\nZeile 2\tmit Tab  und <&> \"Zeichen\" ");
        records.add(records.size() - 1, note);
        ByteArrayOutputStream out = new ByteArrayOutputStream();

        ChronicleXml.write(records, data, out);
        ChronicleXml.Content read = ChronicleXml.read(new ByteArrayInputStream(out.toByteArray()));

        assertEquals(data, read.data());
        assertEquals(new GedcomWriter().format(records), new GedcomWriter().format(read.records()));
        assertTrue(out.toString(StandardCharsets.UTF_8).contains("<chronik version=\"5\">"));
    }

    @Test
    void momentsOfPersonsInRecordings() throws Exception {
        ChronicleData data = new ChronicleData();
        data.addMediaItem(new MediaItem("b.mp4", null, List.of(MediaTag.withoutPosition("@I2@")))
                .turned(3).withMoment("@I1@", new MediaMoment(83000)).withMoment("@I1@", new MediaMoment(12345)).withMoment("@I2@", new MediaMoment(0, 0.25, 0.125)));
        ByteArrayOutputStream out = new ByteArrayOutputStream();
        ChronicleXml.write(null, data, out);
        String xml = out.toString(StandardCharsets.UTF_8);
        assertTrue(xml.contains("times=\"0@0.8750,0.2500\""), "the spot belongs to the film as it is in the file");
        assertTrue(xml.contains("turns=\"3\""), "a video can be turned too");
        assertTrue(xml.contains("times=\"12.345 83\""), xml);
        assertEquals(data, ChronicleXml.read(new ByteArrayInputStream(out.toByteArray())).data());

        String odd = xml.replace("12.345 83", "x -1 7.5  1e9");
        assertEquals(List.of(7500L), ChronicleXml.read(new ByteArrayInputStream(odd.getBytes(StandardCharsets.UTF_8)))
                .data().getMediaItem("b.mp4").tags().get(1).times());
    }

    @Test
    void datePlaceAndDescriptionOfMediaRoundTrip() throws Exception {
        ChronicleData data = new ChronicleData();
        MediaDetails details = new MediaDetails("ABT 1946", "Ulm, Germany", "Line 1 <&> \"x\"\n\n  Line 3 ä");
        data.addMediaItem(new MediaItem("a.jpg", "A", List.of(new MediaTag("@I1@", 0.25, 0.5)))
                .turned(1).withDetails(details));
        data.addMediaItem(new MediaItem("b.mp3", null, List.of()).withDetails(new MediaDetails(null, null, "\u0001Song")));
        data.addMediaItem(new MediaItem("c.jpg", null, List.of()));
        data.addMediaItem(new MediaItem("d.jpg", null, List.of())
                .withDetails(new MediaDetails(null, "Lima", null, new Coordinates(-12.04637, -77.04279))));
        ByteArrayOutputStream out = new ByteArrayOutputStream();
        ChronicleXml.write(null, data, out);
        ChronicleData read = ChronicleXml.read(new ByteArrayInputStream(out.toByteArray())).data();

        assertEquals(data.getMediaItem("a.jpg"), read.getMediaItem("a.jpg"));
        assertEquals("Song", read.getMediaItem("b.mp3").details().note());
        assertTrue(read.getMediaItem("c.jpg").details().isEmpty());
        assertEquals(data.getMediaItem("d.jpg"), read.getMediaItem("d.jpg"));
    }

    @Test
    void controlCharactersNotAllowedInXmlAreDropped() throws Exception {
        List<GedcomNode> records = List.of(new GedcomNode(0, "@N1@", "NOTE", "a\u0001b\u0008c"));
        ByteArrayOutputStream out = new ByteArrayOutputStream();
        ChronicleXml.write(records, new ChronicleData(), out);
        ChronicleXml.Content read = ChronicleXml.read(new ByteArrayInputStream(out.toByteArray()));
        assertEquals("abc", read.records().get(0).getValue());
    }

    @Test
    void rejectsNewerFormatVersionAndDoctype() {
        assertThrows(IOException.class, () -> ChronicleXml.read(new ByteArrayInputStream(
                "<chronik version=\"99\"/>".getBytes(StandardCharsets.UTF_8))));
        assertThrows(IOException.class, () -> ChronicleXml.read(new ByteArrayInputStream(
                "<!DOCTYPE x [<!ENTITY e SYSTEM \"file:///c:/windows/win.ini\">]><chronik version=\"1\">&e;</chronik>"
                        .getBytes(StandardCharsets.UTF_8))));
    }

    @Test
    void opensChronicleWithMedia() throws Exception {
        try (ChronicleDocument doc = ChronicleDocument.open(sampleChronicle())) {
            assertEquals(ChronicleDocument.Format.CHRONICLE, doc.getFormat());
            assertEquals(11, doc.getTree().getPersons().size());
            // an older chronicle: its media get their place in the media folder (named after the title)
            MediaItem image = doc.getData().getMediaOf("@I1@").get(0);
            assertEquals("Media/Photos/Heinrich 1950.png", image.file());
            assertEquals(List.of(new MediaTag("@I1@", 0.5, 0.25)), image.tags());
            assertEquals(FAKE_IMAGE.length, image.size());
            assertNotNull(image.fingerprint());
            assertArrayEquals(FAKE_IMAGE, Files.readAllBytes(doc.resolveMedia(image)));
            assertEquals(1, doc.getConvertedMedia());
            assertFalse(Files.exists(dir.resolve("Media")), "nothing changes next to the file before saving");
            assertFalse(doc.isImported());
            assertTrue(doc.isModified(), "saving makes the chronicle file small");
        }
    }

    @Test
    void gedcomFileIsImported() throws Exception {
        try (ChronicleDocument doc = ChronicleDocument.open(sampleGed())) {
            assertEquals(ChronicleDocument.Format.GEDCOM, doc.getFormat());
            assertTrue(doc.isImported());
            assertTrue(doc.getData().isEmpty());
        }
    }

    @Test
    void savingChronicleKeepsEditsDataAndMedia() throws Exception {
        Path chronicle = sampleChronicle();
        try (ChronicleDocument doc = ChronicleDocument.open(chronicle)) {
            Person karl = doc.getTree().getPerson("@I3@");
            PersonData d = PersonData.of(karl);
            doc.getTree().updatePerson(karl, new PersonData("Carl", d.surname(), d.sex(), d.birthDate(),
                    d.birthPlace(), d.deceased(), d.deathDate(), d.deathPlace(), d.occupation(), d.notes(),
                    false, false));
            doc.save();
        }
        try (ZipFile zip = new ZipFile(chronicle.toFile())) {
            assertNull(zip.getEntry("stammbaum.ged"), "new format: the family tree is inside chronik.xml");
            String xml = new String(zip.getInputStream(zip.getEntry("chronik.xml")).readAllBytes(), StandardCharsets.UTF_8);
            assertTrue(xml.contains("<chronik version=\"5\">"));
            assertTrue(xml.contains("<stammbaum>"));
            assertEquals(1, zip.size(), "the media are no longer inside the chronicle file");
        }
        assertArrayEquals(FAKE_IMAGE, Files.readAllBytes(dir.resolve("Media/Photos/Heinrich 1950.png")));
        try (ChronicleDocument reopened = ChronicleDocument.open(chronicle)) {
            assertEquals("Carl", reopened.getTree().getPerson("@I3@").getGivenName());
            assertEquals(1, reopened.getData().getMediaOf("@I1@").size());
            assertEquals(0, reopened.getConvertedMedia());
            assertFalse(reopened.isModified());
            assertEquals(dir.resolve("Media/Photos/Heinrich 1950.png").toAbsolutePath(),
                    reopened.resolveMedia(reopened.getData().getMediaOf("@I1@").get(0)));
        }
    }

    @Test
    void gedcomCanBeSavedAsChronicle() throws Exception {
        Path ged = sampleGed();
        Path chronicle = dir.resolve("neu.chronik");
        try (ChronicleDocument doc = ChronicleDocument.open(ged)) {
            doc.saveAs(chronicle);
            assertEquals(ChronicleDocument.Format.CHRONICLE, doc.getFormat());
            assertEquals(chronicle.toAbsolutePath(), doc.getFile());
            assertFalse(doc.isImported());
        }
        assertTrue(ChronicleArchive.isArchive(chronicle));
        assertFalse(ChronicleArchive.isArchive(ged));
        try (ChronicleDocument reopened = ChronicleDocument.open(chronicle)) {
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
        assertThrows(IOException.class, () -> ChronicleDocument.open(evil));
        assertFalse(Files.exists(dir.getParent().resolve("ausserhalb.txt")));
    }

    @Test
    void rejectsArchiveWithoutFamilyTree() throws Exception {
        Path broken = dir.resolve("leer.chronik");
        try (OutputStream out = Files.newOutputStream(broken); ZipOutputStream zip = new ZipOutputStream(out)) {
            put(zip, "chronik.xml", "<chronik version=\"1\"/>".getBytes(StandardCharsets.UTF_8));
        }
        IOException e = assertThrows(IOException.class, () -> ChronicleDocument.open(broken));
        assertTrue(ErrorText.of(e).contains("Stammbaum"));
    }
}
