package cjherm.familytreeviewer.model;

import cjherm.familytreeviewer.TestData;
import cjherm.familytreeviewer.chronicle.ChronicleDocument;
import cjherm.familytreeviewer.chronicle.ChronicleXml;
import org.junit.jupiter.api.Test;
import org.junit.jupiter.api.io.TempDir;

import java.io.ByteArrayInputStream;
import java.io.ByteArrayOutputStream;
import java.io.IOException;
import java.nio.charset.StandardCharsets;
import java.nio.file.Files;
import java.nio.file.Path;
import java.util.List;

import static org.junit.jupiter.api.Assertions.assertArrayEquals;
import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertFalse;
import static org.junit.jupiter.api.Assertions.assertNull;
import static org.junit.jupiter.api.Assertions.assertThrows;
import static org.junit.jupiter.api.Assertions.assertTrue;

class PortraitTest {

    @TempDir
    Path dir;

    private static ChronicleData dataWithImage() {
        ChronicleData data = new ChronicleData();
        data.addMediaItem(new MediaItem("media/a.jpg", "Hochzeit", List.of(new MediaTag("@I1@", 0.4, 0.3))));
        return data;
    }

    private static String xml(ChronicleData data) throws IOException {
        ByteArrayOutputStream out = new ByteArrayOutputStream();
        ChronicleXml.write(null, data, out);
        return out.toString(StandardCharsets.UTF_8);
    }

    private static ChronicleData read(String xml) throws IOException {
        return ChronicleXml.read(new ByteArrayInputStream(xml.getBytes(StandardCharsets.UTF_8))).data();
    }

    // --- Model ------------------------------------------------------------------

    @Test
    void valuesAreClamped() {
        Portrait p = new Portrait("@I1@", "media/a.jpg", -0.5, 1.5, 0.0);
        assertEquals(0, p.x());
        assertEquals(1, p.y());
        assertEquals(Portrait.MIN_SIZE, p.size());
    }

    @Test
    void pixelRectHasPassportFormatAndStaysInsideImage() {
        // landscape 900 × 450: largest possible height 450, so at 0.5 it is 225 high and 175 wide (35 : 45).
        // a centre at the very bottom right is pushed inwards.
        Portrait p = new Portrait("@I1@", "media/a.jpg", 1, 1, 0.5);
        assertArrayEquals(new double[] {725, 225, 175, 225}, p.pixelRect(900, 450), 1e-9);

        Portrait back = Portrait.fromPixels("@I1@", "media/a.jpg", 725, 225, 225, 900, 450);
        assertArrayEquals(new double[] {725, 225, 175, 225}, back.pixelRect(900, 450), 1e-9);

        // portrait 350 × 1000: the width limits, largest possible height = 350 / (35/45) = 450.
        assertEquals(450, Portrait.maxHeight(350, 1000), 1e-9);
        assertArrayEquals(new double[] {0, 275, 350, 450},
                new Portrait("@I1@", "media/a.jpg", 0.5, 0.5, 1).pixelRect(350, 1000), 1e-9);
    }

    @Test
    void turningAnImageTakesTagsAndPortraitsAlong() throws IOException {
        ChronicleData data = dataWithImage();
        data.setPortrait(new Portrait("@I1@", "media/a.jpg", 0.4, 0.3, 0.5));
        ChronicleData before = data.copy();

        data.turnImage("media/a.jpg", 1, 900, 450);
        MediaItem image = data.getMediaItem("media/a.jpg");
        assertEquals(1, image.quarterTurns());
        assertEquals(0.7, image.tags().get(0).x(), 1e-9);
        assertEquals(0.4, image.tags().get(0).y(), 1e-9);
        // 450 × 900 now: the crop keeps its height of 225 pixels around the same spot (315, 360)
        assertArrayEquals(new double[] {227.5, 247.5, 175, 225},
                data.getPortrait("@I1@").pixelRect(450, 900), 1e-9);

        String xml = xml(data);
        assertTrue(xml.contains("turns=\"1\""));
        assertTrue(xml.contains("x=\"0.4000\" y=\"0.3000\""), "in the file the spots belong to the image not turned");
        MediaItem read = read(xml).getMediaItem("media/a.jpg");
        assertEquals(1, read.quarterTurns());
        assertEquals(0.7, read.tags().get(0).x(), 1e-4);
        assertEquals(0.4, read.tags().get(0).y(), 1e-4);
        Portrait portrait = read(xml).getPortrait("@I1@");
        assertEquals(0.7, portrait.x(), 1e-4);
        assertEquals(0.4, portrait.y(), 1e-4);

        data.turnImage("media/a.jpg", -1, 450, 900);
        assertEquals(0, data.getMediaItem("media/a.jpg").quarterTurns());
        assertArrayEquals(before.getPortrait("@I1@").pixelRect(900, 450),
                data.getPortrait("@I1@").pixelRect(900, 450), 1e-9);
        assertFalse(xml(data).contains("turns"));
    }

    @Test
    void portraitRequiresExistingImageAndIsRemovedWithIt() {
        ChronicleData data = dataWithImage();
        assertThrows(IllegalArgumentException.class,
                () -> data.setPortrait(new Portrait("@I1@", "media/fehlt.jpg", 0.5, 0.5, 0.3)));

        data.setPortrait(new Portrait("@I1@", "media/a.jpg", 0.4, 0.3, 0.3));
        data.setPortrait(new Portrait("@I1@", "media/a.jpg", 0.5, 0.5, 0.2)); // replaced
        assertEquals(1, data.getPortraits().size());
        assertEquals(0.2, data.getPortrait("@I1@").size());

        data.removeMediaItem("media/a.jpg");
        assertNull(data.getPortrait("@I1@"));
        assertTrue(data.isEmpty());
    }

    @Test
    void settingPortraitLinksPersonToImage() {
        ChronicleData data = dataWithImage();
        data.setPortrait(new Portrait("@I2@", "media/a.jpg", 0.5, 0.5, 0.3));

        assertTrue(data.getMediaItem("media/a.jpg").shows("@I2@"));
        // an existing tag with a spot stays unchanged
        data.setPortrait(new Portrait("@I1@", "media/a.jpg", 0.4, 0.3, 0.3));
        assertEquals(List.of(new MediaTag("@I1@", 0.4, 0.3), MediaTag.withoutPosition("@I2@")),
                data.getMediaItem("media/a.jpg").tags());
    }

    // --- Format ------------------------------------------------------------------

    @Test
    void xmlRoundTripWithPortraits() throws Exception {
        ChronicleData data = dataWithImage();
        data.setPortrait(new Portrait("@I1@", "media/a.jpg", 0.4213, 0.3102, 0.25));

        String xml = xml(data);

        assertTrue(xml.contains("<portraits>"));
        assertEquals(data, read(xml));
    }

    @Test
    void chronicleWithoutPortraitsHasNoPortraitsElement() throws Exception {
        String xml = xml(dataWithImage());
        assertFalse(xml.contains("portraits"));
    }

    @Test
    void invalidPortraitEntriesAreSkipped() throws Exception {
        ChronicleData data = read("""
                <chronik version="2">
                  <images><image file="media/a.jpg"/></images>
                  <portraits>
                    <portrait person="@I1@" image="media/fehlt.jpg" x="0.5" y="0.5" size="0.3"/>
                    <portrait person="@I2@" image="media/a.jpg" x="0.5"/>
                    <portrait person="@I3@" image="media/a.jpg" x="0.5" y="0.5" size="0.3"/>
                  </portraits>
                </chronik>
                """);
        assertEquals(1, data.getPortraits().size());
        assertEquals("@I3@", data.getPortraits().iterator().next().personId());
    }

    // --- Chronicle ------------------------------------------------------------------

    @Test
    void portraitCanBeUndoneAndIsSaved() throws Exception {
        Path ged = dir.resolve("familie.ged");
        TestData.copySample(ged);
        Path source = dir.resolve("foto.jpg");
        Files.write(source, new byte[] {1, 2, 3});
        Path chronicle = dir.resolve("familie.chronik");

        try (ChronicleDocument doc = ChronicleDocument.open(ged)) {
            FamilyTree tree = doc.getTree();
            MediaItem image = doc.importImage(source);
            tree.editMedia(EditDescription.Media.added(1), d -> d.addMediaItem(image));
            Portrait portrait = new Portrait("@I1@", image.file(), 0.5, 0.4, 0.3);

            EditDescription.Media setPortrait = EditDescription.Media.ofPerson(
                    EditDescription.MediaChange.SET_PORTRAIT, "@I1@", tree.getPerson("@I1@"), null);
            assertTrue(tree.editMedia(setPortrait, d -> d.setPortrait(portrait)));
            tree.undo();
            assertNull(tree.getChronicleData().getPortrait("@I1@"));
            tree.redo();
            assertEquals(portrait, tree.getChronicleData().getPortrait("@I1@"));

            doc.saveAs(chronicle);
        }
        try (ChronicleDocument reopened = ChronicleDocument.open(chronicle)) {
            assertEquals(new Portrait("@I1@", reopened.getData().getMediaItems().get(0).file(), 0.5, 0.4, 0.3),
                    reopened.getData().getPortrait("@I1@"));
        }
    }
}
