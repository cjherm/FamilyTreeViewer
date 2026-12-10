package de.familytreeviewer.model;

import de.familytreeviewer.chronik.ChronikArchive;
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
import java.util.zip.ZipEntry;
import java.util.zip.ZipFile;

import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertFalse;
import static org.junit.jupiter.api.Assertions.assertNull;
import static org.junit.jupiter.api.Assertions.assertThrows;
import static org.junit.jupiter.api.Assertions.assertTrue;

class MediaTest {

    @TempDir
    Path dir;

    @Test
    void typeFromExtension() {
        assertEquals(MediaType.IMAGE, MediaType.of("Hochzeit.JPG"));
        assertEquals(MediaType.AUDIO, MediaType.of("oma-erzaehlt.mp3"));
        assertEquals(MediaType.VIDEO, MediaType.of("feier.mp4"));
        assertEquals(MediaType.VIDEO, MediaType.of("alt.avi"));
        assertNull(MediaType.of("notiz.txt"));
        assertNull(MediaType.of("ohne-endung"));

        assertTrue(MediaType.isPlayableInApp("feier.MP4"));
        assertTrue(MediaType.isPlayableInApp("oma.m4a"));
        assertFalse(MediaType.isPlayableInApp("alt.avi"));
        assertFalse(MediaType.isPlayableInApp("musik.flac"));
    }

    @Test
    void importAcceptsAudioAndVideoButImportImageOnlyImages() throws Exception {
        Path ged = dir.resolve("familie.ged");
        Files.copy(Path.of("src/test/resources/familie-mueller.ged"), ged);
        try (ChronikDocument doc = ChronikDocument.open(ged)) {
            ChronikImage video = doc.importMedia(file("Goldene Hochzeit.mp4"));
            assertEquals(MediaType.VIDEO, video.type());
            assertEquals("Goldene Hochzeit", video.title());
            assertTrue(video.file().endsWith(".mp4"));
            assertEquals(MediaType.AUDIO, doc.importMedia(file("oma.wav")).type());

            assertThrows(IOException.class, () -> doc.importMedia(file("notiz.txt")));
            assertThrows(IOException.class, () -> doc.importImage(file("feier.mp4")));
        }
    }

    @Test
    void xmlWritesMediaElementsAndVersion3OnlyWhenNeeded() throws Exception {
        ChronikData data = new ChronikData();
        data.addImage(new ChronikImage("media/a.jpg", "Foto", List.of(new ImageTag("@I1@", 0.2, 0.3))));
        assertTrue(xml(data).contains("version=\"1\""), "nur Bilder: Version 1");

        data.addImage(new ChronikImage("media/b.mp4", "Feier", List.of(ImageTag.withoutPosition("@I2@"))));
        String xml = xml(data);
        assertTrue(xml.contains("version=\"3\""));
        assertTrue(xml.contains("<media file=\"media/b.mp4\""));
        assertTrue(xml.contains("<image file=\"media/a.jpg\""));

        ChronikData read = ChronikXml.read(new ByteArrayInputStream(xml.getBytes(StandardCharsets.UTF_8)));
        assertEquals(data, read);
        assertEquals(List.of("media/a.jpg", "media/b.mp4"),
                read.getImages().stream().map(ChronikImage::file).toList(), "Reihenfolge bleibt erhalten");
    }

    @Test
    void mediaTagsNeverHaveASpotAndPortraitsNeedAnImage() throws Exception {
        String xml = """
                <chronik version="3"><images>
                  <media file="media/b.mp4"><tag person="@I1@" x="0.5" y="0.5"/></media>
                </images><portraits>
                  <portrait person="@I1@" image="media/b.mp4" x="0.5" y="0.5" size="0.5"/>
                </portraits></chronik>""";
        ChronikData data = ChronikXml.read(new ByteArrayInputStream(xml.getBytes(StandardCharsets.UTF_8)));
        assertFalse(data.getImage("media/b.mp4").tags().get(0).isPositioned());
        assertTrue(data.getPortraits().isEmpty());
        assertThrows(IllegalArgumentException.class,
                () -> data.setPortrait(new Portrait("@I1@", "media/b.mp4", 0.5, 0.5, 0.5)));
    }

    @Test
    void compressedMediaAreStoredWithoutRecompression() throws Exception {
        Path source = Files.createDirectories(dir.resolve("src"));
        byte[] repetitive = "abc".repeat(20_000).getBytes(StandardCharsets.UTF_8);
        Files.createDirectories(source.resolve("media"));
        Files.write(source.resolve("media/v.mp4"), repetitive);
        Files.write(source.resolve("chronik.xml"), repetitive);
        Path zip = dir.resolve("a.zip");
        try (var out = Files.newOutputStream(zip)) {
            ChronikArchive.create(source, List.of("media/v.mp4", "chronik.xml"), out);
        }
        try (ZipFile file = new ZipFile(zip.toFile())) {
            ZipEntry video = file.getEntry("media/v.mp4");
            ZipEntry xml = file.getEntry("chronik.xml");
            assertTrue(video.getCompressedSize() >= repetitive.length, "Video nicht komprimiert");
            assertTrue(xml.getCompressedSize() < repetitive.length / 10, "XML komprimiert");
        }
    }

    private Path file(String name) throws IOException {
        Path file = dir.resolve(name);
        Files.write(file, new byte[]{1, 2, 3});
        return file;
    }

    private static String xml(ChronikData data) throws IOException {
        ByteArrayOutputStream out = new ByteArrayOutputStream();
        ChronikXml.write(data, out);
        return out.toString(StandardCharsets.UTF_8);
    }
}
