package cjherm.familytreeviewer.log;

import cjherm.familytreeviewer.AppSettings;

import java.io.IOException;
import java.nio.file.FileAlreadyExistsException;
import java.nio.file.Files;
import java.nio.file.Path;
import java.time.LocalDateTime;
import java.time.format.DateTimeFormatter;
import java.util.Comparator;
import java.util.List;
import java.util.regex.Pattern;
import java.util.stream.Stream;

/**
 * The log files: one per program start in {@code %LOCALAPPDATA%\FamilyTreeViewer\logs}, named after
 * the start time ({@code 2026_12_16__23_22_12.log}; a second start in the same second gets
 * {@code _2}, {@code _3}, …). Only the newest {@link AppSettings#getMaxLogFiles()} files are kept.
 * <p>
 * Problems with the folder never stop the program: then there is simply no log file.
 */
public final class LogFiles {

    /** For tests: another folder instead of the real one. */
    static final String DIR_PROPERTY = "familytreeviewer.logs";

    private static final DateTimeFormatter NAME = DateTimeFormatter.ofPattern("yyyy_MM_dd__HH_mm_ss");
    /** Names written by this class; nothing else in the folder is ever deleted. */
    private static final Pattern OWN_FILE = Pattern.compile("\\d{4}_\\d{2}_\\d{2}__\\d{2}_\\d{2}_\\d{2}(_\\d+)?\\.log");

    /** The log file of this program start, or {@code null} if it could not be created. */
    private static Path current;

    private LogFiles() {
    }

    /** {@code %LOCALAPPDATA%\FamilyTreeViewer\logs} (or the system property {@link #DIR_PROPERTY}). */
    public static Path directory() {
        String configured = System.getProperty(DIR_PROPERTY);
        if (configured != null && !configured.isBlank()) {
            return Path.of(configured);
        }
        String localAppData = System.getenv("LOCALAPPDATA");
        Path base = localAppData != null && !localAppData.isBlank()
                ? Path.of(localAppData) : Path.of(System.getProperty("user.home"), "AppData", "Local");
        return base.resolve("FamilyTreeViewer").resolve("logs");
    }

    /** Creates the log file of this program start and deletes the oldest ones above the limit. */
    public static void start() {
        try {
            current = create(directory(), LocalDateTime.now());
            prune(directory(), AppSettings.getMaxLogFiles(), current);
        } catch (IOException | RuntimeException e) {
            current = null; // no log file this time; the program runs anyway
        }
    }

    /** The log file of this program start, or {@code null}. */
    public static Path current() {
        return current;
    }

    /** Deletes the oldest log files above the limit (e.g. after the limit was lowered in the settings). */
    public static void prune() {
        try {
            prune(directory(), AppSettings.getMaxLogFiles(), current);
        } catch (IOException | RuntimeException e) {
            // tried again at the next start
        }
    }

    /** Creates a new, empty log file named after {@code start}. */
    static Path create(Path dir, LocalDateTime start) throws IOException {
        Files.createDirectories(dir);
        String base = NAME.format(start);
        for (int n = 1; ; n++) {
            Path file = dir.resolve(n == 1 ? base + ".log" : base + "_" + n + ".log");
            try {
                return Files.createFile(file);
            } catch (FileAlreadyExistsException e) {
                // started twice in the same second: next number
            }
        }
    }

    /**
     * Keeps the newest {@code max} log files (by name, i.e. by start time) and deletes the others;
     * {@code keep} (the current file) is never deleted.
     */
    static void prune(Path dir, int max, Path keep) throws IOException {
        if (!Files.isDirectory(dir)) {
            return;
        }
        List<Path> files;
        try (Stream<Path> list = Files.list(dir)) {
            files = list.filter(p -> OWN_FILE.matcher(p.getFileName().toString()).matches())
                    .filter(Files::isRegularFile)
                    .sorted(Comparator.comparing(LogFiles::sortKey).reversed())
                    .toList();
        }
        int kept = files.contains(keep) ? 1 : 0; // the current file counts first
        for (Path file : files) {
            if (file.equals(keep)) {
                continue;
            }
            if (kept < max) {
                kept++;
                continue;
            }
            try {
                Files.deleteIfExists(file);
            } catch (IOException e) {
                // e.g. still open in an editor: tried again next time
            }
        }
    }

    /** Start time and then the number ("…_10" after "…_9"), so the order is the order of the starts. */
    private static String sortKey(Path file) {
        String name = file.getFileName().toString();
        name = name.substring(0, name.length() - ".log".length());
        String time = name.substring(0, 20);
        String number = name.length() > 20 ? name.substring(21) : "1";
        return time + String.format("%06d", Integer.parseInt(number));
    }
}
