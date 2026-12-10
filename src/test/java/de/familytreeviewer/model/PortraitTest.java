package de.familytreeviewer.model;

import de.familytreeviewer.chronik.ChronikXml;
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

    private static ChronikData dataWithImage() {
        ChronikData data = new ChronikData();
        data.addImage(new ChronikImage("media/a.jpg", "Hochzeit", List.of(new ImageTag("@I1@", 0.4, 0.3))));
        return data;
    }

    private static String xml(ChronikData data) throws IOException {
        ByteArrayOutputStream out = new ByteArrayOutputStream();
        ChronikXml.write(data, out);
        return out.toString(StandardCharsets.UTF_8);
    }

    private static ChronikData read(String xml) throws IOException {
        return ChronikXml.read(new ByteArrayInputStream(xml.getBytes(StandardCharsets.UTF_8)));
    }

    // --- Modell ------------------------------------------------------------------

    @Test
    void valuesAreClamped() {
        Portrait p = new Portrait("@I1@", "media/a.jpg", -0.5, 1.5, 0.0);
        assertEquals(0, p.x());
        assertEquals(1, p.y());
        assertEquals(Portrait.MIN_SIZE, p.size());
    }

    @Test
    void pixelRectHasPassportFormatAndStaysInsideImage() {
        // Querformat 900 × 450: größtmögliche Höhe 450, bei 0,5 also 225 hoch und 175 breit (35 : 45).
        // Mittelpunkt ganz rechts unten wird nach innen geschoben.
        Portrait p = new Portrait("@I1@", "media/a.jpg", 1, 1, 0.5);
        assertArrayEquals(new double[] {725, 225, 175, 225}, p.pixelRect(900, 450), 1e-9);

        Portrait back = Portrait.fromPixels("@I1@", "media/a.jpg", 725, 225, 225, 900, 450);
        assertArrayEquals(new double[] {725, 225, 175, 225}, back.pixelRect(900, 450), 1e-9);

        // Hochformat 350 × 1000: die Breite begrenzt, größtmögliche Höhe = 350 / (35/45) = 450.
        assertEquals(450, Portrait.maxHeight(350, 1000), 1e-9);
        assertArrayEquals(new double[] {0, 275, 350, 450},
                new Portrait("@I1@", "media/a.jpg", 0.5, 0.5, 1).pixelRect(350, 1000), 1e-9);
    }

    @Test
    void portraitRequiresExistingImageAndIsRemovedWithIt() {
        ChronikData data = dataWithImage();
        assertThrows(IllegalArgumentException.class,
                () -> data.setPortrait(new Portrait("@I1@", "media/fehlt.jpg", 0.5, 0.5, 0.3)));

        data.setPortrait(new Portrait("@I1@", "media/a.jpg", 0.4, 0.3, 0.3));
        data.setPortrait(new Portrait("@I1@", "media/a.jpg", 0.5, 0.5, 0.2)); // ersetzt
        assertEquals(1, data.getPortraits().size());
        assertEquals(0.2, data.getPortrait("@I1@").size());

        data.removeImage("media/a.jpg");
        assertNull(data.getPortrait("@I1@"));
        assertTrue(data.isEmpty());
    }

    @Test
    void settingPortraitLinksPersonToImage() {
        ChronikData data = dataWithImage();
        data.setPortrait(new Portrait("@I2@", "media/a.jpg", 0.5, 0.5, 0.3));

        assertTrue(data.getImage("media/a.jpg").shows("@I2@"));
        // vorhandene Markierung mit Stelle bleibt unverändert
        data.setPortrait(new Portrait("@I1@", "media/a.jpg", 0.4, 0.3, 0.3));
        assertEquals(List.of(new ImageTag("@I1@", 0.4, 0.3), ImageTag.withoutPosition("@I2@")),
                data.getImage("media/a.jpg").tags());
    }

    // --- Format ------------------------------------------------------------------

    @Test
    void xmlRoundTripWithPortraitsUsesVersion2() throws Exception {
        ChronikData data = dataWithImage();
        data.setPortrait(new Portrait("@I1@", "media/a.jpg", 0.4213, 0.3102, 0.25));

        String xml = xml(data);

        assertTrue(xml.contains("<chronik version=\"2\">"));
        assertEquals(data, read(xml));
    }

    @Test
    void chronikWithoutPortraitsStaysVersion1() throws Exception {
        String xml = xml(dataWithImage());
        assertTrue(xml.contains("<chronik version=\"1\">"));
        assertFalse(xml.contains("portraits"));
    }

    @Test
    void invalidPortraitEntriesAreSkipped() throws Exception {
        ChronikData data = read("""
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

    // --- Chronik ------------------------------------------------------------------

    @Test
    void portraitCanBeUndoneAndIsSaved() throws Exception {
        Path ged = dir.resolve("familie.ged");
        Files.copy(Path.of("src/test/resources/familie-mueller.ged"), ged);
        Path source = dir.resolve("foto.jpg");
        Files.write(source, new byte[] {1, 2, 3});
        Path chronik = dir.resolve("familie.chronik");

        try (ChronikDocument doc = ChronikDocument.open(ged)) {
            FamilyTree tree = doc.getTree();
            ChronikImage image = doc.importImage(source);
            tree.editImages("Bild hinzufügen", d -> d.addImage(image));
            Portrait portrait = new Portrait("@I1@", image.file(), 0.5, 0.4, 0.3);

            assertTrue(tree.editImages("Porträt festlegen", d -> d.setPortrait(portrait)));
            tree.undo();
            assertNull(tree.getChronikData().getPortrait("@I1@"));
            tree.redo();
            assertEquals(portrait, tree.getChronikData().getPortrait("@I1@"));

            doc.saveAs(chronik, ChronikDocument.Format.CHRONIK);
        }
        try (ChronikDocument reopened = ChronikDocument.open(chronik)) {
            assertEquals(new Portrait("@I1@", reopened.getData().getImages().get(0).file(), 0.5, 0.4, 0.3),
                    reopened.getData().getPortrait("@I1@"));
        }
    }
}
