package cjherm.familytreeviewer.model;

import cjherm.familytreeviewer.TestData;
import cjherm.familytreeviewer.chronicle.ChronicleArchive;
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

        assertEquals(MediaType.IMAGE, MediaType.of("Scan.TIFF"));
        assertEquals(MediaType.IMAGE, MediaType.of("DSC_0001.NEF"));
        assertNull(MediaType.of("IMG_0001.heic"));
        assertEquals(MediaType.AUDIO, MediaType.of("memo.amr"));
        assertEquals(MediaType.VIDEO, MediaType.of("00001.MTS"));
        assertTrue(MediaType.isShownByJavaFx("Hochzeit.JPG"));
        assertFalse(MediaType.isShownByJavaFx("Scan.tif"));
        assertTrue(MediaType.isSpecialImage("bild.webp"));
        assertFalse(MediaType.isSpecialImage("Scan.tif"));

        assertTrue(MediaType.isPlayableInApp("feier.MP4"));
        assertTrue(MediaType.isPlayableInApp("iphone.mov"));
        assertTrue(MediaType.isPlayableInApp("oma.m4a"));
        assertFalse(MediaType.isPlayableInApp("alt.avi"));
        assertFalse(MediaType.isPlayableInApp("musik.flac"));
    }

    @Test
    void importAcceptsAudioAndVideoButImportImageOnlyImages() throws Exception {
        Path ged = dir.resolve("familie.ged");
        TestData.copySample(ged);
        try (ChronicleDocument doc = ChronicleDocument.open(ged)) {
            MediaItem video = doc.importMedia(file("Goldene Hochzeit.mp4"));
            assertEquals(MediaType.VIDEO, video.type());
            assertEquals("Goldene Hochzeit", video.title());
            assertTrue(video.file().endsWith(".mp4"));
            assertEquals(MediaType.AUDIO, doc.importMedia(file("oma.wav")).type());

            assertThrows(IOException.class, () -> doc.importMedia(file("notiz.txt")));
            assertThrows(IOException.class, () -> doc.importImage(file("feier.mp4")));
        }
    }

    @Test
    void xmlWritesMediaElements() throws Exception {
        ChronicleData data = new ChronicleData();
        data.addMediaItem(new MediaItem("media/a.jpg", "Foto", List.of(new MediaTag("@I1@", 0.2, 0.3))));
        assertFalse(xml(data).contains("<media"));

        data.addMediaItem(new MediaItem("media/b.mp4", "Feier", List.of(MediaTag.withoutPosition("@I2@"))));
        String xml = xml(data);
        assertTrue(xml.contains("version=\"5\""));
        assertTrue(xml.contains("<media file=\"media/b.mp4\""));
        assertTrue(xml.contains("<image file=\"media/a.jpg\""));

        ChronicleData read = ChronicleXml.read(new ByteArrayInputStream(xml.getBytes(StandardCharsets.UTF_8))).data();
        assertEquals(data, read);
        assertEquals(List.of("media/a.jpg", "media/b.mp4"),
                read.getMediaItems().stream().map(MediaItem::file).toList(), "Reihenfolge bleibt erhalten");
    }

    @Test
    void mediaTagsNeverHaveASpotAndPortraitsNeedAnImage() throws Exception {
        String xml = """
                <chronik version="3"><images>
                  <media file="media/b.mp4"><tag person="@I1@" x="0.5" y="0.5"/></media>
                </images><portraits>
                  <portrait person="@I1@" image="media/b.mp4" x="0.5" y="0.5" size="0.5"/>
                </portraits></chronik>""";
        ChronicleData data = ChronicleXml.read(new ByteArrayInputStream(xml.getBytes(StandardCharsets.UTF_8))).data();
        assertFalse(data.getMediaItem("media/b.mp4").tags().get(0).isPositioned());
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
            ChronicleArchive.create(source, List.of("media/v.mp4", "chronik.xml"), out);
        }
        try (ZipFile file = new ZipFile(zip.toFile())) {
            ZipEntry video = file.getEntry("media/v.mp4");
            ZipEntry xml = file.getEntry("chronik.xml");
            assertTrue(video.getCompressedSize() >= repetitive.length, "video not compressed");
            assertTrue(xml.getCompressedSize() < repetitive.length / 10, "XML compressed");
        }
    }

    private Path file(String name) throws IOException {
        Path file = dir.resolve(name);
        Files.write(file, new byte[]{1, 2, 3});
        return file;
    }

    private static String xml(ChronicleData data) throws IOException {
        ByteArrayOutputStream out = new ByteArrayOutputStream();
        ChronicleXml.write(null, data, out);
        return out.toString(StandardCharsets.UTF_8);
    }
}
