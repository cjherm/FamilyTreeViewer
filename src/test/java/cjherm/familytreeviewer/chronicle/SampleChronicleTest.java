package cjherm.familytreeviewer.chronicle;

import cjherm.familytreeviewer.model.MediaItem;
import org.junit.jupiter.api.Test;
import org.junit.jupiter.api.io.TempDir;

import java.nio.file.Files;
import java.nio.file.Path;

import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertTrue;

class SampleChronicleTest {

    private static final Path SHIPPED = Path.of("sample-chronicle", "Sample_Chronicle.chronik");

    @TempDir
    Path dir;

    @Test
    void copyIsCompleteAndKeptWhenItExists() throws Exception {
        Path copy = SampleChronicle.copy(SHIPPED, dir);
        assertEquals(dir.resolve("Sample_Chronicle").resolve("Sample_Chronicle.chronik"), copy);
        try (ChronicleDocument doc = ChronicleDocument.open(copy)) {
            assertTrue(doc.getTree().getPersons().size() >= 30);
            assertEquals(SampleChronicle.CHRONICLE_ID, doc.getTree().getChronicleId());
            assertTrue(doc.getData().getPortraits().stream()
                    .anyMatch(p -> p.personId().equals(SampleChronicle.START_PERSON)), "start person with a portrait");
            for (MediaItem item : doc.getData().getMediaItems()) {
                assertTrue(Files.isRegularFile(doc.resolveMedia(item)), item.file());
                assertTrue(doc.resolveMedia(item).startsWith(dir), "nothing outside the copy: " + item.file());
            }
        }
        Files.writeString(copy, "changed by the user");
        SampleChronicle.copy(SHIPPED, dir);
        assertEquals("changed by the user", Files.readString(copy));
    }
}
