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
        Path file = LogFiles.create(dir, LocalDateTime.of(2026, 12, 16, 23, 22, 12));
        assertEquals("2026_12_16__23_22_12.log", file.getFileName().toString());
        assertTrue(Files.isRegularFile(file));
    }

    @Test
    void secondStartInTheSameSecondGetsANumber() throws IOException {
        LocalDateTime start = LocalDateTime.of(2026, 12, 16, 23, 22, 12);
        LogFiles.create(dir, start);
        assertEquals("2026_12_16__23_22_12_2.log", LogFiles.create(dir, start).getFileName().toString());
        assertEquals("2026_12_16__23_22_12_3.log", LogFiles.create(dir, start).getFileName().toString());
    }

    @Test
    void keepsTheNewestAndDeletesTheOldest() throws IOException {
        Path current = null;
        for (int day = 1; day <= 25; day++) {
            current = LogFiles.create(dir, LocalDateTime.of(2026, 12, day, 10, 0, 0));
        }
        LogFiles.prune(dir, 20, current);
        List<String> names = names();
        assertEquals(20, names.size());
        assertEquals("2026_12_06__10_00_00.log", names.get(0), "the five oldest are deleted");
        assertEquals("2026_12_25__10_00_00.log", names.get(19));
    }

    @Test
    void numberedFilesAreSortedByNumber() throws IOException {
        LocalDateTime start = LocalDateTime.of(2026, 12, 16, 23, 22, 12);
        Path current = null;
        for (int i = 0; i < 10; i++) {
            current = LogFiles.create(dir, start); // …12.log, …12_2.log … …12_10.log
        }
        LogFiles.prune(dir, 1, current);
        assertEquals(List.of("2026_12_16__23_22_12_10.log"), names());
    }

    @Test
    void currentFileAndForeignFilesStay() throws IOException {
        Path current = LogFiles.create(dir, LocalDateTime.of(2020, 1, 1, 0, 0, 0)); // oldest name, still current
        LogFiles.create(dir, LocalDateTime.of(2026, 1, 1, 0, 0, 0));
        LogFiles.create(dir, LocalDateTime.of(2026, 1, 2, 0, 0, 0));
        Files.writeString(dir.resolve("notes.txt"), "mine");
        Files.writeString(dir.resolve("crash.log"), "mine");
        LogFiles.prune(dir, 1, current);
        assertEquals(List.of("2020_01_01__00_00_00.log", "crash.log", "notes.txt"), names());
    }
}
