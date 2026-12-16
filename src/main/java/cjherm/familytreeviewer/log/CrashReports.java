package cjherm.familytreeviewer.log;

import java.io.IOException;
import java.nio.charset.StandardCharsets;
import java.nio.file.Files;
import java.nio.file.Path;
import java.nio.file.StandardCopyOption;
import java.time.Instant;
import java.time.LocalDateTime;
import java.time.ZoneId;
import java.time.format.DateTimeFormatter;
import java.util.ArrayList;
import java.util.Comparator;
import java.util.LinkedHashSet;
import java.util.List;
import java.util.Set;
import java.util.stream.Stream;

/**
 * Crash reports of the Java runtime itself ({@code hs_err_pid<n>.log}, written when the JVM
 * crashes, e.g. in graphics drivers). The built program tells Java to write them into its
 * {@code app} folder ({@code -XX:ErrorFile}, see build.gradle.kts); if that is not writable, Java
 * uses the current or the temp folder. The next start moves them into the log folder as
 * {@code <time>_hs_err_pid<n>.log} and logs their summary. Only the newest {@link #KEEP} are kept.
 */
final class CrashReports {

    static final int KEEP = 5;
    private static final DateTimeFormatter NAME = DateTimeFormatter.ofPattern("yyyy_MM_dd__HH_mm_ss");

    private CrashReports() {
    }

    /** Folders where Java may have written a crash report. */
    static List<Path> candidates() {
        Set<Path> dirs = new LinkedHashSet<>();
        String exe = System.getProperty("jpackage.app-path");
        if (exe != null) {
            Path exeDir = Path.of(exe).toAbsolutePath().getParent();
            if (exeDir != null) {
                dirs.add(exeDir.resolve("app"));
                dirs.add(exeDir);
            }
        }
        dirs.add(Path.of(System.getProperty("user.dir")).toAbsolutePath());
        dirs.add(Path.of(System.getProperty("java.io.tmpdir")).toAbsolutePath());
        return new ArrayList<>(dirs);
    }

    /** Moves the crash reports from {@code dirs} into {@code logDir}; returns the moved files. */
    static List<Path> collect(List<Path> dirs, Path logDir) {
        List<Path> moved = new ArrayList<>();
        for (Path dir : dirs) {
            if (!Files.isDirectory(dir) || dir.equals(logDir)) {
                continue;
            }
            List<Path> reports;
            try (Stream<Path> list = Files.list(dir)) {
                reports = list.filter(p -> p.getFileName().toString().matches("hs_err_pid\\d+\\.log")).toList();
            } catch (IOException | RuntimeException e) {
                continue;
            }
            for (Path report : reports) {
                try {
                    Files.createDirectories(logDir);
                    LocalDateTime time = LocalDateTime.ofInstant(
                            Instant.ofEpochMilli(Files.getLastModifiedTime(report).toMillis()), ZoneId.systemDefault());
                    Path target = logDir.resolve(NAME.format(time) + "_" + report.getFileName());
                    moved.add(Files.move(report, target, StandardCopyOption.REPLACE_EXISTING));
                } catch (IOException | RuntimeException e) {
                    // e.g. a report of another Java program that is still being written: skip it
                }
            }
        }
        prune(logDir);
        return moved;
    }

    /** The lines of the report's summary (those starting with "#", e.g. the problematic frame). */
    static String summary(Path report) {
        try (Stream<String> lines = Files.lines(report, StandardCharsets.ISO_8859_1)) {
            return String.join(System.lineSeparator(),
                    lines.limit(60).filter(l -> l.startsWith("#") && l.length() > 1).limit(20).toList());
        } catch (IOException | RuntimeException e) {
            return "";
        }
    }

    private static void prune(Path logDir) {
        if (!Files.isDirectory(logDir)) {
            return;
        }
        try (Stream<Path> list = Files.list(logDir)) {
            List<Path> reports = list.filter(p -> p.getFileName().toString().matches(".*_hs_err_pid\\d+\\.log"))
                    .sorted(Comparator.comparing((Path p) -> p.getFileName().toString()).reversed())
                    .toList();
            for (Path old : reports.subList(Math.min(KEEP, reports.size()), reports.size())) {
                Files.deleteIfExists(old);
            }
        } catch (IOException | RuntimeException e) {
            // next start
        }
    }
}
