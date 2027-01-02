package cjherm.familytreeviewer.chronicle;

import cjherm.familytreeviewer.TestData;
import cjherm.familytreeviewer.gedcom.GedcomNode;
import cjherm.familytreeviewer.gedcom.GedcomParser;
import cjherm.familytreeviewer.gedcom.GedcomWriter;
import cjherm.familytreeviewer.model.EditDescription;
import cjherm.familytreeviewer.model.MediaDetails;
import cjherm.familytreeviewer.model.MediaItem;
import cjherm.familytreeviewer.model.MediaTag;
import cjherm.familytreeviewer.model.Person;
import cjherm.familytreeviewer.model.PersonData;
import cjherm.familytreeviewer.model.Portrait;
import cjherm.familytreeviewer.ui.export.GedcomExportDialog;
import org.junit.jupiter.api.Test;
import org.junit.jupiter.api.io.TempDir;

import java.nio.charset.StandardCharsets;
import javax.imageio.ImageIO;
import java.awt.image.BufferedImage;
import java.nio.file.Files;
import java.nio.file.Path;
import java.time.LocalDate;
import java.time.MonthDay;
import java.util.List;

import static org.junit.jupiter.api.Assertions.assertArrayEquals;
import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertFalse;
import static org.junit.jupiter.api.Assertions.assertNull;
import static org.junit.jupiter.api.Assertions.assertTrue;

class GedcomExportTest {

    /** The words of the app (the tests run in German). */
    private static final GedcomExport.Words WORDS = GedcomExportDialog.words();

    @TempDir
    Path dir;

    private ChronicleDocument open() throws Exception {
        Path ged = dir.resolve("familie.ged");
        TestData.copySample(ged);
        return ChronicleDocument.open(ged);
    }

    @Test
    void headerIsGedcom551AndAppTagsAreRemoved() throws Exception {
        List<GedcomNode> records = new GedcomParser().parse("""
                0 HEAD
                1 SOUR AnderesProgramm
                1 GEDC
                2 VERS 5.5
                1 CHAR ANSEL
                1 LANG German
                1 _FTV_ID 0123abcd
                1 _FTV_NAMEDAYS N
                1 _FTV_NAMEDAY_CALENDAR POLISH
                1 _FTV_MEDIA LINK
                0 @I1@ INDI
                1 NAME Anna /Muster/
                1 _NAMEDAY 26 JUL
                1 _NOSIBLINGS Y
                1 _FTV_LIFETEXT Ein eigener Text.
                1 _FREMD bleibt
                0 TRLR
                """);
        List<GedcomNode> out = GedcomExport.prepare(records, "x.ged", LocalDate.of(2026, 12, 10), WORDS.unknownSubmitter());

        GedcomNode head = out.get(0);
        assertEquals("HEAD", head.getTag());
        assertEquals("FamilyTreeViewer", head.childValue("SOUR"));
        assertEquals("10 DEC 2026", head.childValue("DATE"));
        assertEquals("x.ged", head.childValue("FILE"));
        assertEquals("UTF-8", head.childValue("CHAR"));
        assertEquals("German", head.childValue("LANG"));
        assertNull(head.childValue("_FTV_ID"), "the Chronicle Preferences are FamilyTreeViewer's own");
        assertNull(head.childValue("_FTV_NAMEDAYS"));
        assertNull(head.childValue("_FTV_NAMEDAY_CALENDAR"));
        assertNull(head.childValue("_FTV_MEDIA"));
        GedcomNode gedc = head.child("GEDC").orElseThrow();
        assertEquals("5.5.1", gedc.childValue("VERS"));
        assertEquals("LINEAGE-LINKED", gedc.childValue("FORM"));

        // required in 5.5.1: a submitter that also exists
        String subm = head.childValue("SUBM");
        assertTrue(out.stream().anyMatch(r -> r.getTag().equals("SUBM") && subm.equals(r.getXref())));

        GedcomNode person = out.stream().filter(r -> r.getTag().equals("INDI")).findFirst().orElseThrow();
        assertTrue(person.child("_NAMEDAY").isEmpty());
        assertTrue(person.child("_NOSIBLINGS").isEmpty());
        assertTrue(person.child("_FTV_LIFETEXT").isEmpty());
        assertEquals("bleibt", person.childValue("_FREMD"), "data of other programs is kept");
        assertEquals("TRLR", out.get(out.size() - 1).getTag());

        // original unchanged
        assertEquals("26 JUL", records.get(1).childValue("_NAMEDAY"));
    }

    @Test
    void existingSubmitterIsKept() throws Exception {
        List<GedcomNode> out = GedcomExport.prepare(
                TestData.sampleRecords(), "x.ged", LocalDate.now(), WORDS.unknownSubmitter());
        assertEquals("@U1@", out.get(0).childValue("SUBM"));
        assertEquals(1, out.stream().filter(r -> r.getTag().equals("SUBM")).count());
    }

    @Test
    void exportWritesUtf8WithCrlfWithoutBomOrAppTags() throws Exception {
        Path target = dir.resolve("export.ged");
        try (ChronicleDocument doc = open()) {
            Person anna = doc.getTree().getPerson("@I2@");
            doc.getTree().updatePerson(anna, PersonData.of(anna).withNameDay(MonthDay.of(7, 26)));

            GedcomExport.Result result = doc.exportGedcom(target, false, WORDS);
            assertEquals(11, result.persons());
            assertNull(result.mediaDir());
            assertTrue(doc.isModified(), "exporting does not save the chronik");
        }
        byte[] bytes = Files.readAllBytes(target);
        assertFalse(bytes[0] == (byte) 0xEF, "no BOM");
        String content = new String(bytes, StandardCharsets.UTF_8);
        assertTrue(content.startsWith("0 HEAD\r\n"));
        assertTrue(content.endsWith("0 TRLR\r\n"));
        assertFalse(content.contains("_NAMEDAY"));
        assertTrue(content.contains("Müller"));
        assertEquals(11, new GedcomParser().parse(target).stream().filter(r -> r.getTag().equals("INDI")).count());
    }

    @Test
    void longValuesAreSplitIntoLinesOfAtMost255Characters() throws Exception {
        String longNote = "Sehr lange Notiz ".repeat(60).strip();
        List<GedcomNode> records = new GedcomParser().parse("0 HEAD\n0 @N1@ NOTE x\n0 TRLR\n");
        records.get(1).setValue(longNote);
        String content = new GedcomWriter().format(GedcomExport.prepare(records, "x.ged", LocalDate.now(), WORDS.unknownSubmitter()));
        for (String line : content.split("\r\n")) {
            assertTrue(line.length() <= 255, line);
        }
        GedcomNode note = new GedcomParser().parse(content).stream()
                .filter(r -> "@N1@".equals(r.getXref())).findFirst().orElseThrow();
        assertEquals(longNote, note.getValue());
    }

    @Test
    void mediaAreCopiedAndLinkedWithPortraitFirst() throws Exception {
        Path target = dir.resolve("export.ged");
        Path photo1 = dir.resolve("Hochzeit 1946.jpg");
        Path photo2 = dir.resolve("Porträt.png");
        Path audio = dir.resolve("Oma.mp3");
        Files.write(photo1, new byte[]{1});
        Files.write(photo2, new byte[]{2});
        Files.write(audio, new byte[]{3});
        try (ChronicleDocument doc = open()) {
            MediaItem a = doc.importMedia(photo1).withTag(new MediaTag("@I1@", 0.5, 0.5));
            MediaItem b = doc.importMedia(photo2).withTag(MediaTag.withoutPosition("@I1@"));
            MediaItem c = doc.importMedia(audio).withTitle("Oma: erzählt").withTag(MediaTag.withoutPosition("@I1@"));
            doc.getTree().editMedia(EditDescription.Media.added(2), d -> {
                d.addMediaItem(a);
                d.addMediaItem(b);
                d.addMediaItem(c);
                d.setPortrait(new Portrait("@I1@", b.file(), 0.5, 0.5, 0.5));
                d.replaceMediaItem(d.getMediaItem(b.file())
                        .withDetails(new MediaDetails("12 JUN 1946", "Ulm, Germany", "First line\nSecond line")));
            });
            GedcomExport.Result result = doc.exportGedcom(target, true, WORDS);
            assertEquals(3, result.mediaFiles());
            assertEquals(dir.resolve("export_Medien"), result.mediaDir());
        }
        assertArrayEquals(new byte[]{1}, Files.readAllBytes(dir.resolve("export_Medien/Hochzeit 1946.jpg")));
        assertTrue(Files.exists(dir.resolve("export_Medien/Oma_ erzählt.mp3")));

        GedcomNode heinrich = new GedcomParser().parse(target).stream()
                .filter(r -> "@I1@".equals(r.getXref())).findFirst().orElseThrow();
        List<GedcomNode> objects = heinrich.children("OBJE");
        assertEquals(3, objects.size());
        GedcomNode first = objects.get(0).child("FILE").orElseThrow();
        assertEquals("export_Medien/Porträt.png", first.getValue(), "portrait image first");
        assertEquals("png", first.childValue("FORM"));
        assertEquals("Porträt", objects.get(0).childValue("TITL"));
        assertEquals("12.06.1946 · Ulm, Germany\nFirst line\nSecond line", objects.get(0).childValue("NOTE"));
        assertTrue(objects.get(1).children("NOTE").isEmpty(), "no note without details");
    }

    /** Windows recognizes images by their content, so a TIFF named .webp stands for the formats that are converted. */
    @Test
    void specialImagesBecomeJpgAndUnreadableOnesStay() throws Exception {
        Path target = dir.resolve("export.ged");
        Path readable = dir.resolve("Hof.webp");
        ImageIO.write(new BufferedImage(8, 4, BufferedImage.TYPE_INT_RGB), "tiff", readable.toFile());
        Path broken = dir.resolve("Garten.webp");
        Files.write(broken, new byte[]{1, 2, 3});
        Path tiff = dir.resolve("Scan.tif");
        Files.write(tiff, new byte[]{4});
        try (ChronicleDocument doc = open()) {
            for (Path file : List.of(readable, broken, tiff)) {
                MediaItem item = doc.importMedia(file).withTag(MediaTag.withoutPosition("@I1@"));
                doc.getTree().editMedia(EditDescription.Media.added(1), d -> d.addMediaItem(item));
            }
            assertEquals(3, doc.exportGedcom(target, true, WORDS).mediaFiles());
        }
        assertEquals(8, ImageIO.read(dir.resolve("export_Medien/Hof.jpg").toFile()).getWidth());
        assertFalse(Files.exists(dir.resolve("export_Medien/Hof.webp")));
        assertArrayEquals(new byte[]{1, 2, 3}, Files.readAllBytes(dir.resolve("export_Medien/Garten.webp")));
        assertFalse(Files.exists(dir.resolve("export_Medien/Garten.jpg")));
        List<String> forms = new GedcomParser().parse(target).stream()
                .filter(r -> "@I1@".equals(r.getXref())).findFirst().orElseThrow().children("OBJE").stream()
                .map(o -> o.child("FILE").orElseThrow().childValue("FORM")).toList();
        assertEquals(List.of("jpg", "webp", "tif"), forms);
    }

    @Test
    void safeFileNamesAndForms() {
        assertEquals("a_b_c", GedcomExport.safeFileName("a/b:c", WORDS.mediumName()));
        assertEquals("Medium", GedcomExport.safeFileName(" ... ", WORDS.mediumName()));
        assertEquals("jpg", GedcomExport.form("media/x.JPEG"));
        assertEquals("tif", GedcomExport.form("media/x.tiff"));
        assertEquals("mp4", GedcomExport.form("media/x.mp4"));
    }
}
