package cjherm.familytreeviewer.log;

import org.junit.jupiter.api.AfterEach;
import org.junit.jupiter.api.Test;
import org.junit.jupiter.api.io.TempDir;

import java.io.IOException;
import java.nio.file.Files;
import java.nio.file.Path;
import java.time.LocalDateTime;
import java.time.LocalTime;
import java.util.List;
import java.util.concurrent.atomic.AtomicReference;

import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertFalse;
import static org.junit.jupiter.api.Assertions.assertNull;
import static org.junit.jupiter.api.Assertions.assertTrue;

class LogTest {

    @TempDir
    Path dir;

    @AfterEach
    void reset() {
        Log.close();
        Log.setDebug(true);
    }

    private String read(Path file) throws IOException {
        return Files.readString(file);
    }

    @Test
    void lineFormat() {
        String line = Log.format(LocalTime.of(23, 22, 13, 456_000_000), Log.Level.INFO, "JavaFX Application Thread",
                "file", "Opened x.chronik", null);
        assertEquals("23:22:13.456 INFO  [FX] file     Opened x.chronik" + System.lineSeparator(), line);
    }

    @Test
    void stackTraceAndFurtherLinesAreIndented() {
        String text = Log.format(LocalTime.NOON, Log.Level.ERROR, "main", "app", "first\nsecond",
                new IllegalStateException("broken"));
        String[] lines = text.split(System.lineSeparator());
        assertEquals("    second", lines[1]);
        assertEquals("    java.lang.IllegalStateException: broken", lines[2]);
        assertTrue(lines[3].startsWith("    \tat "), lines[3]);
    }

    @Test
    void writesEntriesAndTheEndMarker() throws IOException {
        Path file = dir.resolve("a.log");
        Log.open(file);
        Log.info("app", "hello");
        Log.debug("app", "details");
        Log.setDebug(false);
        Log.debug("app", "hidden");
        Log.close();
        String text = read(file);
        String thread = Thread.currentThread().getName();
        assertTrue(text.contains("INFO  [" + thread + "] app      hello"), text);
        assertTrue(text.contains("DEBUG [" + thread + "] app      details"), text);
        assertFalse(text.contains("hidden"));
        assertEquals(LogFiles.End.NORMAL, LogFiles.endOf(file));
    }

    @Test
    void withoutEndMarkerTheRunCountsAsAbnormal() throws IOException {
        Path crashed = dir.resolve("b.log");
        Files.writeString(crashed, "12:00:00.000 INFO  [main] app      started" + System.lineSeparator());
        assertEquals(LogFiles.End.ABNORMAL, LogFiles.endOf(crashed));
        Path empty = Files.createFile(dir.resolve("c.log")); // from a version without logging
        assertEquals(LogFiles.End.UNKNOWN, LogFiles.endOf(empty));
    }

    @Test
    void previousIsTheNewestOtherLog() throws IOException {
        Path older = LogFiles.create(dir, "0.3.0", LocalDateTime.of(2026, 12, 1, 8, 0, 0));
        Path newer = LogFiles.create(dir, "0.3.0", LocalDateTime.of(2026, 12, 2, 8, 0, 0));
        Path current = LogFiles.create(dir, "0.3.0", LocalDateTime.of(2026, 12, 3, 8, 0, 0));
        assertEquals(newer, LogFiles.previous(dir, current));
        assertEquals(older, LogFiles.previous(dir, newer));
        assertNull(LogFiles.previous(dir, older));
    }

    @Test
    void stopsAtTheSizeLimit() throws IOException {
        Path file = dir.resolve("big.log");
        Files.write(file, new byte[(int) Log.MAX_BYTES - 100]);
        Log.open(file);
        Log.info("app", "x".repeat(500));
        Log.info("app", "after the limit");
        Log.close();
        String tail = read(file).substring((int) Log.MAX_BYTES - 100);
        assertTrue(tail.startsWith("Log file limit of 10 MB reached"), tail);
        assertFalse(tail.contains("after the limit"));
    }

    @Test
    void userFolderIsHidden() {
        Path inHome = Path.of(System.getProperty("user.home"), "Documents", "family.chronik");
        assertEquals("%USERPROFILE%" + java.io.File.separator + "Documents" + java.io.File.separator + "family.chronik",
                Log.path(inHome));
        String home = System.getProperty("user.home");
        assertEquals("-Da=%USERPROFILE%\\x -Db=%USERPROFILE%\\y",
                Log.withoutUserName("-Da=" + home.toUpperCase() + "\\x -Db=" + home + "\\y"));
    }

    @Test
    void watchdogReportsAHangAndTheRecovery() throws IOException {
        Path file = dir.resolve("hang.log");
        Log.open(file);
        long[] now = {0};
        AtomicReference<Runnable> pending = new AtomicReference<>();
        HangWatchdog watchdog = new HangWatchdog(pending::set, () -> now[0], 5_000);
        watchdog.tick();               // sends a task to the "UI thread", which does not run it
        now[0] = 3_000;
        watchdog.tick();               // 3 s: not yet
        assertFalse(read(file).contains("has not responded"));
        now[0] = 6_000;
        watchdog.tick();               // 6 s: hang reported with all threads
        now[0] = 9_000;
        watchdog.tick();               // reported only once
        now[0] = 12_000;
        pending.get().run();           // the UI thread runs again
        Log.close();
        String text = read(file);
        assertEquals(1, text.split("has not responded for 6 s", -1).length - 1);
        assertTrue(text.contains("\"" + Thread.currentThread().getName() + "\" RUNNABLE"), "thread dump with the test's own thread");
        assertTrue(text.contains("responds again after 12 s"));
    }

    @Test
    void crashReportsAreMovedAndSummarized() throws IOException {
        Path appDir = Files.createDirectories(dir.resolve("app"));
        Path logs = dir.resolve("logs");
        Files.writeString(appDir.resolve("hs_err_pid1234.log"), String.join(System.lineSeparator(),
                "#", "# A fatal error has been detected by the Java Runtime Environment:", "#",
                "#  EXCEPTION_ACCESS_VIOLATION (0xc0000005) at pc=0x0, pid=1234", "", "---------------  S U M M A R Y"));
        Files.writeString(appDir.resolve("other.log"), "not a crash report");
        List<Path> moved = CrashReports.collect(List.of(appDir), logs);
        assertEquals(1, moved.size());
        assertTrue(moved.get(0).getFileName().toString().endsWith("_hs_err_pid1234.log"));
        assertFalse(Files.exists(appDir.resolve("hs_err_pid1234.log")));
        assertTrue(Files.exists(appDir.resolve("other.log")));
        assertTrue(CrashReports.summary(moved.get(0)).contains("EXCEPTION_ACCESS_VIOLATION"));
    }

    @Test
    void onlyTheNewestCrashReportsAreKept() throws IOException {
        Path logs = Files.createDirectories(dir.resolve("logs"));
        for (int i = 1; i <= 7; i++) {
            Files.writeString(logs.resolve("2026_12_0" + i + "__10_00_00_hs_err_pid" + i + ".log"), "#");
        }
        CrashReports.collect(List.of(), logs);
        try (var list = Files.list(logs)) {
            assertEquals(CrashReports.KEEP, list.count());
        }
        assertFalse(Files.exists(logs.resolve("2026_12_01__10_00_00_hs_err_pid1.log")));
    }
}
