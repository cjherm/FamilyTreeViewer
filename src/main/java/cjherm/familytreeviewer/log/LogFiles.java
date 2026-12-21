package cjherm.familytreeviewer.log;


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
 * the program version and the start time ({@code ftv_0_3_0_log__2026_12_16__23_22_12.log}; a second start in the
 * same second gets {@code _2}, {@code _3}, …). Only the newest files are kept (their number is a setting, passed in
 * at the start).
 * <p>
 * Files of versions before 0.3.0 have no prefix ({@code 2026_12_16__23_22_12.log}): they still count as log files
 * for pruning and for the "previous start" check. The order is always the start time, not the version.
 * <p>
 * Problems with the folder never stop the program: then there is simply no log file.
 */
public final class LogFiles {

    /** For tests: another folder instead of the real one. */
    static final String DIR_PROPERTY = "familytreeviewer.logs";

    private static final DateTimeFormatter NAME = DateTimeFormatter.ofPattern("yyyy_MM_dd__HH_mm_ss");
    /**
     * Names written by this class, with the version prefix or (older versions) without; nothing else in the folder
     * is ever deleted. Group 1 is the start time with the number, without the prefix.
     */
    private static final Pattern OWN_FILE = Pattern.compile(
            "(?:ftv_[0-9A-Za-z_]+?_log__)?(\\d{4}_\\d{2}_\\d{2}__\\d{2}_\\d{2}_\\d{2}(?:_\\d+)?)\\.log");

    /** The log file of this program start, or {@code null} if it could not be created (static: see {@link Log}). */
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

    /**
     * Creates the log file of this program start and deletes the oldest ones above the limit.
     *
     * @param maxFiles number of log files to keep (setting)
     * @param version  program version, part of the file name
     * @return the new file, or {@code null} if it could not be created (the program runs anyway)
     */
    static Path start(int maxFiles, String version) {
        try {
            current = create(directory(), version, LocalDateTime.now());
            prune(directory(), maxFiles, current);
        } catch (IOException | RuntimeException e) {
            current = null;
        }
        return current;
    }

    /** The newest log file started before {@code current} (the previous start), or {@code null}. */
    static Path previous(Path dir, Path current) {
        if (!Files.isDirectory(dir)) {
            return null;
        }
        String currentKey = sortKey(current);
        try (Stream<Path> list = Files.list(dir)) {
            return list.filter(p -> OWN_FILE.matcher(p.getFileName().toString()).matches())
                    .filter(p -> sortKey(p).compareTo(currentKey) < 0)
                    .max(Comparator.comparing(LogFiles::sortKey))
                    .orElse(null);
        } catch (IOException | RuntimeException e) {
            return null;
        }
    }

    /** How the program of a log file ended. */
    enum End { NORMAL, ABNORMAL, UNKNOWN }

    /**
     * Whether the program that wrote {@code log} ended normally (its last line is the end marker);
     * {@link End#UNKNOWN} for an empty file (written by a version without logging).
     */
    static End endOf(Path log) {
        try {
            long size = Files.size(log);
            if (size == 0) {
                return End.UNKNOWN;
            }
            byte[] tail;
            try (var channel = Files.newByteChannel(log)) {
                long from = Math.max(0, size - 512);
                channel.position(from);
                java.nio.ByteBuffer buffer = java.nio.ByteBuffer.allocate((int) (size - from));
                while (buffer.hasRemaining() && channel.read(buffer) > 0) {
                    // read the end of the file
                }
                tail = buffer.array();
            }
            String end = new String(tail, java.nio.charset.StandardCharsets.UTF_8).strip();
            return end.endsWith(Log.END_MARKER) ? End.NORMAL : End.ABNORMAL;
        } catch (IOException | RuntimeException e) {
            return End.UNKNOWN;
        }
    }

    /** The log file of this program start, or {@code null}. */
    public static Path current() {
        return current;
    }

    /** Deletes the oldest log files above {@code maxFiles} (e.g. after the limit was lowered in the settings). */
    public static void prune(int maxFiles) {
        try {
            prune(directory(), maxFiles, current);
        } catch (IOException | RuntimeException e) {
            // tried again at the next start
        }
    }

    /** Creates a new, empty log file named after {@code version} and {@code start}. */
    static Path create(Path dir, String version, LocalDateTime start) throws IOException {
        Files.createDirectories(dir);
        String base = prefix(version) + NAME.format(start);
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

    /** {@code ftv_0_3_0_log__} for version {@code 0.3.0}; anything but letters and digits becomes {@code _}. */
    static String prefix(String version) {
        String safe = version == null ? "" : version.replaceAll("[^0-9A-Za-z]+", "_").replaceAll("^_+|_+$", "");
        return "ftv_" + (safe.isEmpty() ? "0_0_0" : safe) + "_log__";
    }

    /** Start time and then the number ("…_10" after "…_9"), so the order is the order of the starts. */
    private static String sortKey(Path file) {
        var matcher = OWN_FILE.matcher(file.getFileName().toString());
        String name = matcher.matches() ? matcher.group(1) : file.getFileName().toString();
        String time = name.substring(0, 20);
        String number = name.length() > 20 ? name.substring(21) : "1";
        return time + String.format("%06d", Integer.parseInt(number));
    }
}
