package cjherm.familytreeviewer.update;

import cjherm.familytreeviewer.config.AppVersion;
import org.junit.jupiter.api.Test;
import org.junit.jupiter.api.io.TempDir;

import java.io.IOException;
import java.nio.file.Files;
import java.nio.file.Path;
import java.time.Instant;
import java.util.List;
import java.util.Map;

import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertNull;
import static org.junit.jupiter.api.Assertions.assertThrows;
import static org.junit.jupiter.api.Assertions.assertTrue;

class UpdaterTest {

    private static final String RELEASE = """
            {
              "tag_name": "v1.2.0",
              "published_at": "2026-12-20T14:05:00Z",
              "body": "- Added updates.\\r\\n- Fixed \\"quotes\\" and \\u00e4.",
              "draft": false,
              "assets": [
                {"name": "FamilyTreeViewer-1.2.0.zip.sha256", "size": 90,
                 "browser_download_url": "https://github.com/x/y/releases/download/v1.2.0/FamilyTreeViewer-1.2.0.zip.sha256"},
                {"name": "FamilyTreeViewer-1.2.0.zip", "size": 5.4E7,
                 "browser_download_url": "https://github.com/x/y/releases/download/v1.2.0/FamilyTreeViewer-1.2.0.zip"}
              ]
            }
            """;

    @Test
    void comparesVersionsAsNumbers() {
        assertTrue(AppVersion.compare("1.10.0", "1.9.2") > 0);
        assertTrue(AppVersion.compare("v1.2", "1.2.0") == 0);
        assertTrue(AppVersion.compare("1.0.0", "1.0.1") < 0);
        assertTrue(AppVersion.compare("2.0.0-beta", "1.9.9") > 0);
    }

    @Test
    void knowsItsVersion() {
        assertTrue(AppVersion.version().matches("\\d+\\.\\d+\\.\\d+"), AppVersion.version());
        assertTrue(AppVersion.built() != null, "build time is written by the build");
    }

    @Test
    void readsJson() {
        Object value = Json.parse("{\"a\": [1, 2.5, true, null, \"x\\ny\"], \"b\": {}}");
        assertEquals(Map.of("a", java.util.Arrays.asList(1.0, 2.5, true, null, "x\ny"), "b", Map.of()), value);
        assertThrows(IllegalArgumentException.class, () -> Json.parse("{\"a\": }"));
        assertThrows(IllegalArgumentException.class, () -> Json.parse("[1, 2"));
        assertThrows(IllegalArgumentException.class, () -> Json.parse("{} x"));
    }

    @Test
    void leavesTheDownloadExplanationOutOfTheNotes() {
        assertEquals("- Added updates.", Release.notes("- Added updates.\n\n" + Release.DOWNLOAD_MARKER
                + "\n## Download\n1. Unpack the zip."));
        assertEquals("- Added updates.", Release.notes("  - Added updates.\n"));
    }

    @Test
    void readsRelease() throws IOException {
        Release release = Release.fromJson(RELEASE, true);
        assertEquals("1.2.0", release.version());
        assertEquals(Instant.parse("2026-12-20T14:05:00Z"), release.published());
        assertEquals("- Added updates.\r\n- Fixed \"quotes\" and ä.", release.notes());
        assertTrue(release.zip().toString().endsWith("/FamilyTreeViewer-1.2.0.zip"));
        assertTrue(release.checksum().toString().endsWith("/FamilyTreeViewer-1.2.0.zip.sha256"));
        assertEquals(54_000_000L, release.size());
    }

    @Test
    void releaseWithoutProgramOrChecksumIsRejected() {
        String noChecksum = RELEASE.replace("FamilyTreeViewer-1.2.0.zip.sha256\", \"size\"", "other.txt\", \"size\"");
        assertThrows(IOException.class, () -> Release.fromJson(noChecksum, true));
        assertThrows(IOException.class, () -> Release.fromJson("{\"tag_name\": \"v1.0.0\", \"assets\": []}", true));
        assertThrows(IOException.class, () -> Release.fromJson("<html>", true));
    }

    @Test
    void plainHttpOnlyForTests() {
        String http = RELEASE.replace("https://", "http://");
        assertThrows(IOException.class, () -> Release.fromJson(http, true));
        assertTrue(assertDoesNotThrow(() -> Release.fromJson(http, false)).zip().toString().startsWith("http://"));
    }

    private static <T> T assertDoesNotThrow(org.junit.jupiter.api.function.ThrowingSupplier<T> supplier) {
        return org.junit.jupiter.api.Assertions.assertDoesNotThrow(supplier);
    }

    @Test
    void readsChecksumFile() throws IOException {
        String hash = "AB".repeat(32);
        assertEquals(hash.toLowerCase(), Updater.parseChecksum("﻿" + hash + "  FamilyTreeViewer-1.2.0.zip"));
        assertThrows(IOException.class, () -> Updater.parseChecksum("not a checksum"));
    }

    @Test
    void findsTheProgramFolder(@TempDir Path dir) throws IOException {
        Path program = Files.createDirectories(dir.resolve("FamilyTreeViewer"));
        assertNull(Updater.findProgram(dir));
        Files.writeString(program.resolve("FamilyTreeViewer.exe"), "");
        assertEquals(program, Updater.findProgram(dir));
        assertEquals(program, Updater.findProgram(program));
    }

    @Test
    void reportsTheResultOnce(@TempDir Path dir) throws IOException {
        String before = System.getProperty(Updater.WORK_PROPERTY);
        System.setProperty(Updater.WORK_PROPERTY, dir.toString());
        try {
            Files.write(dir.resolve("result.txt"), List.of("﻿failed", "1.2.0", "Access denied.", "Line 2"));
            Files.createDirectories(dir.resolve("new").resolve("FamilyTreeViewer"));
            Updater.Result result = Updater.takeResult().orElseThrow();
            assertEquals(new Updater.Result(false, "1.2.0", "Access denied.\nLine 2"), result);
            assertTrue(Updater.takeResult().isEmpty());
            assertTrue(Files.notExists(dir.resolve("new")), "leftovers are removed");
        } finally {
            if (before == null) {
                System.clearProperty(Updater.WORK_PROPERTY);
            } else {
                System.setProperty(Updater.WORK_PROPERTY, before);
            }
        }
    }
}
