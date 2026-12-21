package cjherm.familytreeviewer.log;

import org.junit.jupiter.api.Test;
import org.junit.jupiter.api.io.TempDir;

import java.io.IOException;
import java.nio.file.Files;
import java.nio.file.Path;
import java.time.LocalDateTime;
import java.util.List;
import java.util.stream.Stream;

import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertTrue;

class LogFilesTest {

    @TempDir
    Path dir;

    private List<String> names() throws IOException {
        try (Stream<Path> list = Files.list(dir)) {
            return list.map(p -> p.getFileName().toString()).sorted().toList();
        }
    }

    @Test
    void nameIsTheStartTime() throws IOException {
        Path file = LogFiles.create(dir, "0.3.0", LocalDateTime.of(2026, 12, 16, 23, 22, 12));
        assertEquals("ftv_0_3_0_log__2026_12_16__23_22_12.log", file.getFileName().toString());
        assertTrue(Files.isRegularFile(file));
    }

    @Test
    void secondStartInTheSameSecondGetsANumber() throws IOException {
        LocalDateTime start = LocalDateTime.of(2026, 12, 16, 23, 22, 12);
        LogFiles.create(dir, "0.3.0", start);
        assertEquals("ftv_0_3_0_log__2026_12_16__23_22_12_2.log", LogFiles.create(dir, "0.3.0", start).getFileName().toString());
        assertEquals("ftv_0_3_0_log__2026_12_16__23_22_12_3.log", LogFiles.create(dir, "0.3.0", start).getFileName().toString());
    }

    @Test
    void keepsTheNewestAndDeletesTheOldest() throws IOException {
        Path current = null;
        for (int day = 1; day <= 25; day++) {
            current = LogFiles.create(dir, "0.3.0", LocalDateTime.of(2026, 12, day, 10, 0, 0));
        }
        LogFiles.prune(dir, 20, current);
        List<String> names = names();
        assertEquals(20, names.size());
        assertEquals("ftv_0_3_0_log__2026_12_06__10_00_00.log", names.get(0), "the five oldest are deleted");
        assertEquals("ftv_0_3_0_log__2026_12_25__10_00_00.log", names.get(19));
    }

    @Test
    void numberedFilesAreSortedByNumber() throws IOException {
        LocalDateTime start = LocalDateTime.of(2026, 12, 16, 23, 22, 12);
        Path current = null;
        for (int i = 0; i < 10; i++) {
            current = LogFiles.create(dir, "0.3.0", start); // …12.log, …12_2.log … …12_10.log
        }
        LogFiles.prune(dir, 1, current);
        assertEquals(List.of("ftv_0_3_0_log__2026_12_16__23_22_12_10.log"), names());
    }

    @Test
    void currentFileAndForeignFilesStay() throws IOException {
        Path current = LogFiles.create(dir, "0.3.0", LocalDateTime.of(2020, 1, 1, 0, 0, 0)); // oldest name, still current
        LogFiles.create(dir, "0.3.0", LocalDateTime.of(2026, 1, 1, 0, 0, 0));
        LogFiles.create(dir, "0.3.0", LocalDateTime.of(2026, 1, 2, 0, 0, 0));
        Files.writeString(dir.resolve("notes.txt"), "mine");
        Files.writeString(dir.resolve("crash.log"), "mine");
        LogFiles.prune(dir, 1, current);
        assertEquals(List.of("crash.log", "ftv_0_3_0_log__2020_01_01__00_00_00.log", "notes.txt"), names());
    }

    @Test
    void prefixIsTheVersionWithUnderscores() {
        assertEquals("ftv_0_3_0_log__", LogFiles.prefix("0.3.0"));
        assertEquals("ftv_1_0_0_beta_log__", LogFiles.prefix("1.0.0-beta"));
        assertEquals("ftv_0_0_0_log__", LogFiles.prefix(""));
    }

    @Test
    void filesOfOlderVersionsWithoutPrefixAreStillLogFiles() throws IOException {
        Files.createFile(dir.resolve("2026_12_01__10_00_00.log")); // before 0.3.0
        Files.createFile(dir.resolve("ftv_0_2_0_log__2026_12_02__10_00_00.log"));
        Path previous = Files.createFile(dir.resolve("2026_12_03__10_00_00.log"));
        Path current = LogFiles.create(dir, "0.3.0", LocalDateTime.of(2026, 12, 4, 10, 0, 0));

        assertEquals(previous, LogFiles.previous(dir, current), "ordered by start time, not by name");
        LogFiles.prune(dir, 2, current);
        assertEquals(List.of("2026_12_03__10_00_00.log", "ftv_0_3_0_log__2026_12_04__10_00_00.log"), names());
    }
}
