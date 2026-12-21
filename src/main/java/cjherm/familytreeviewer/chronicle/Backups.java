package cjherm.familytreeviewer.chronicle;

import java.io.IOException;
import java.nio.file.Files;
import java.nio.file.Path;
import java.nio.file.StandardCopyOption;
import java.time.Clock;
import java.time.LocalDateTime;
import java.time.format.DateTimeFormatter;
import java.time.format.DateTimeParseException;
import java.util.ArrayList;
import java.util.Comparator;
import java.util.List;
import java.util.Optional;
import java.util.regex.Matcher;
import java.util.regex.Pattern;
import java.util.stream.Stream;

/**
 * Backups of a chronicle file (user's wish 2026-12-21): before a chronicle file is overwritten for the first time
 * after opening, the file as it was is copied into the folder {@code Backups} next to it, as
 * {@code <Name>_yyyy-MM-dd_HH-mm-ss.chronik.bak}; only the newest {@link #KEEP} are kept. So the backups are the
 * chronicle at the start of the last sessions. The media are not part of a backup (they lie in the media folder).
 * <p>
 * The folder name is English on purpose, independent of the program's language, like {@link MediaFiles#MEDIA_FOLDER}.
 * The extension is not {@code .chronik}, so a double-click does not open a backup from the wrong folder (its media
 * paths are relative to the chronicle's folder).
 */
public final class Backups {

    /** The folder next to the chronicle file. Never rename it: users' backups lie there. */
    public static final String FOLDER = "Backups";
    /** How many backups of a chronicle are kept. */
    public static final int KEEP = 3;
    /** Extension of a backup. */
    static final String EXTENSION = ChronicleDocument.CHRONICLE_EXTENSION + ".bak";
    /** Extension of a damaged chronicle file put aside when a backup replaces it (never deleted, never listed). */
    static final String DAMAGED_EXTENSION = ChronicleDocument.CHRONICLE_EXTENSION + ".damaged";
    private static final DateTimeFormatter STAMP = DateTimeFormatter.ofPattern("yyyy-MM-dd_HH-mm-ss");

    /** A backup and when it was made. */
    public record Backup(Path file, LocalDateTime time, long size) {
    }

    private Backups() {
    }

    /** The backup folder of a chronicle file. */
    public static Path folder(Path chronicle) {
        return chronicle.toAbsolutePath().normalize().resolveSibling(FOLDER);
    }

    /** The backups of a chronicle file, newest first (empty if there are none). */
    public static List<Backup> list(Path chronicle) throws IOException {
        Path folder = folder(chronicle);
        if (!Files.isDirectory(folder)) {
            return List.of();
        }
        Pattern pattern = pattern(chronicle);
        List<Backup> found = new ArrayList<>();
        try (Stream<Path> files = Files.list(folder)) {
            for (Path file : (Iterable<Path>) files::iterator) {
                Matcher m = pattern.matcher(file.getFileName().toString());
                if (m.matches() && Files.isRegularFile(file)) {
                    try {
                        found.add(new Backup(file, LocalDateTime.parse(m.group(1), STAMP), Files.size(file)));
                    } catch (DateTimeParseException e) {
                        // looks like a backup but is none (e.g. renamed by hand): ignored
                    }
                }
            }
        }
        found.sort(Comparator.comparing(Backup::time).thenComparing(b -> b.file().getFileName().toString())
                .reversed());
        return found;
    }

    /** Whether a chronicle file has backups; {@code false} if the folder can't be read. */
    public static boolean exist(Path chronicle) {
        try {
            return !list(chronicle).isEmpty();
        } catch (IOException e) {
            return false;
        }
    }

    /**
     * Copies the chronicle file into its backup folder and deletes the oldest backups beyond {@link #KEEP}.
     *
     * @return the new backup
     */
    public static Path create(Path chronicle) throws IOException {
        return create(chronicle, Clock.systemDefaultZone());
    }

    static Path create(Path chronicle, Clock clock) throws IOException {
        Path folder = folder(chronicle);
        Files.createDirectories(folder);
        Path target = freeName(folder, baseName(chronicle) + "_" + STAMP.format(LocalDateTime.now(clock)), EXTENSION);
        Path temp = target.resolveSibling(target.getFileName() + ".tmp");
        try {
            Files.copy(chronicle, temp, StandardCopyOption.REPLACE_EXISTING);
            Files.move(temp, target);
        } finally {
            Files.deleteIfExists(temp);
        }
        prune(chronicle);
        return target;
    }

    /** Deletes the oldest backups beyond {@link #KEEP}; one that can't be deleted stays. */
    private static void prune(Path chronicle) throws IOException {
        List<Backup> all = list(chronicle);
        for (Backup old : all.subList(Math.min(KEEP, all.size()), all.size())) {
            try {
                Files.deleteIfExists(old.file());
            } catch (IOException e) {
                // stays; deleted at the next backup
            }
        }
    }

    /**
     * Replaces the chronicle file with a backup. The file as it was is kept: as another backup if
     * {@code keepAsBackup} and it can still be read as a chronicle, otherwise (e.g. it could not be opened) as
     * {@code <Name>_<time>.chronik.damaged} in the backup folder, which is never deleted and never listed, so it can't
     * push a good backup out. Call it only for a closed chronicle.
     */
    public static void restore(Backup backup, Path chronicle, boolean keepAsBackup) throws IOException {
        restore(backup, chronicle, keepAsBackup, Clock.systemDefaultZone());
    }

    static void restore(Backup backup, Path chronicle, boolean keepAsBackup, Clock clock) throws IOException {
        Path absolute = chronicle.toAbsolutePath().normalize();
        // copied first: keeping the current file below may delete the oldest backup, which may be this one
        Path temp = absolute.resolveSibling(absolute.getFileName() + ".restoring");
        try {
            Files.copy(backup.file(), temp, StandardCopyOption.REPLACE_EXISTING);
            if (Files.exists(absolute)) {
                if (keepAsBackup && isReadable(absolute)) {
                    create(absolute, clock);
                } else {
                    Path folder = folder(absolute);
                    Files.createDirectories(folder);
                    Files.copy(absolute, freeName(folder,
                            baseName(absolute) + "_" + STAMP.format(LocalDateTime.now(clock)), DAMAGED_EXTENSION));
                }
            }
            Autosave.moveReplacing(temp, absolute);
        } finally {
            Files.deleteIfExists(temp);
        }
    }

    /**
     * Moves the backups along when a chronicle gets another name or folder: they get the new name. Backups that
     * can't be moved stay where they are.
     */
    public static void move(Path from, Path to) {
        try {
            Path oldFolder = folder(from);
            Path newFolder = folder(to);
            if (oldFolder.equals(newFolder) && baseName(from).equals(baseName(to))) {
                return;
            }
            List<Backup> backups = list(from);
            if (backups.isEmpty()) {
                return;
            }
            Files.createDirectories(newFolder);
            Pattern pattern = pattern(from);
            for (Backup backup : backups) {
                Matcher m = pattern.matcher(backup.file().getFileName().toString());
                if (m.matches()) {
                    try {
                        Files.move(backup.file(), freeName(newFolder, baseName(to) + "_" + m.group(1), EXTENSION));
                    } catch (IOException e) {
                        // stays in the old folder
                    }
                }
            }
            prune(to);
            deleteIfEmpty(oldFolder);
        } catch (IOException e) {
            // the backups stay where they are; they do no harm
        }
    }

    /** Deletes the backup folder if it is empty (e.g. before deleting an empty chronicle's folder). */
    static void deleteIfEmpty(Path folder) {
        try (Stream<Path> entries = Files.list(folder)) {
            if (entries.findAny().isEmpty()) {
                Files.delete(folder);
            }
        } catch (IOException e) {
            // stays; it does no harm
        }
    }

    /** The newest backup of a chronicle file, if any. */
    public static Optional<Backup> newest(Path chronicle) {
        try {
            return list(chronicle).stream().findFirst();
        } catch (IOException e) {
            return Optional.empty();
        }
    }

    /** Whether the file can be read as a chronicle archive (complete ZIP with {@code chronik.xml}). */
    static boolean isReadable(Path file) {
        try (java.util.zip.ZipFile zip = new java.util.zip.ZipFile(file.toFile())) {
            return zip.getEntry(ChronicleArchive.XML_ENTRY) != null;
        } catch (IOException e) {
            return false;
        }
    }

    private static String baseName(Path chronicle) {
        String name = chronicle.getFileName().toString();
        return name.toLowerCase(java.util.Locale.ROOT).endsWith(ChronicleDocument.CHRONICLE_EXTENSION)
                ? name.substring(0, name.length() - ChronicleDocument.CHRONICLE_EXTENSION.length()) : name;
    }

    /** {@code <Name>_<stamp>[_n].chronik.bak}; group 1 = the stamp. */
    private static Pattern pattern(Path chronicle) {
        return Pattern.compile(Pattern.quote(baseName(chronicle))
                        + "_(\\d{4}-\\d{2}-\\d{2}_\\d{2}-\\d{2}-\\d{2})(?:_\\d+)?" + Pattern.quote(EXTENSION),
                Pattern.CASE_INSENSITIVE);
    }

    /** {@code base + extension}, or {@code base_2 + extension} … if taken (two backups in the same second). */
    private static Path freeName(Path folder, String base, String extension) {
        Path candidate = folder.resolve(base + extension);
        for (int n = 2; Files.exists(candidate); n++) {
            candidate = folder.resolve(base + "_" + n + extension);
        }
        return candidate;
    }
}
