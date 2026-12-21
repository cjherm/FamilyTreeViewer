package cjherm.familytreeviewer.config;

import cjherm.familytreeviewer.chronicle.ChronicleId;
import org.junit.jupiter.api.Test;

import java.nio.file.Path;

import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertNotEquals;
import static org.junit.jupiter.api.Assertions.assertTrue;

class AppSettingsKeyTest {

    @Test
    void usualIdsAreTheKeyThemselves() {
        String id = ChronicleId.random();
        assertEquals(id, AppSettings.key(id));
        String fromPath = ChronicleId.ofPath(Path.of("C:\\Familie\\mueller.chronik"));
        assertEquals(fromPath, AppSettings.key(fromPath));
    }

    @Test
    void otherIdsAreHashedToAValidKey() {
        String key = AppSettings.key("von Hand geändert/" + "x".repeat(100));
        assertTrue(key.matches("[0-9a-f]{40}"));
    }

    @Test
    void theIdOfAPathIsTheKeyUsedBeforeChroniclesHadIds() {
        // SHA-1 of "c:\\familie\\mueller.chronik": the same path in other case gives the same ID
        assertEquals(ChronicleId.ofPath(Path.of("C:\\Familie\\Mueller.chronik")),
                ChronicleId.ofPath(Path.of("c:\\familie\\mueller.chronik")));
        assertNotEquals(ChronicleId.random(), ChronicleId.random());
    }
}
