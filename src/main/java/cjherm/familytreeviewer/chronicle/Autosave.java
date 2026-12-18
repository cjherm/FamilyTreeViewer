package cjherm.familytreeviewer.chronicle;

import cjherm.familytreeviewer.log.Log;
import cjherm.familytreeviewer.problem.Problem;
import cjherm.familytreeviewer.problem.ProblemException;

import java.io.IOException;
import java.io.InputStream;
import java.io.OutputStream;
import java.io.Reader;
import java.io.UncheckedIOException;
import java.io.Writer;
import java.nio.channels.FileChannel;
import java.nio.channels.FileLock;
import java.nio.channels.OverlappingFileLockException;
import java.nio.charset.StandardCharsets;
import java.nio.file.AtomicMoveNotSupportedException;
import java.nio.file.DirectoryStream;
import java.nio.file.Files;
import java.nio.file.Path;
import java.nio.file.StandardCopyOption;
import java.nio.file.StandardOpenOption;
import java.time.Instant;
import java.util.ArrayList;
import java.util.Comparator;
import java.util.HashMap;
import java.util.List;
import java.util.Map;
import java.util.Optional;
import java.util.Properties;
import java.util.UUID;
import java.util.stream.Stream;

/**
 * Working directory of an open chronicle, which doubles as an automatic backup.
 * <p>
 * Every open file gets its own directory below {@link #defaultRoot()}
 * ({@code %LOCALAPPDATA%\FamilyTreeViewer\autosave\<random id>}). It holds
 * {@code chronik.xml} (rewritten after every change), the media files (copied only once) and
 * {@code autosave.properties} with the related file, whether there are unsaved changes and
 * when it was last changed.
 * <p>
 * On a normal close the directory is deleted. If it stays behind after a crash with unsaved
 * changes, {@link #find} offers to restore it the next time the file is opened. A lock file
 * prevents two program windows from editing the same file at the same time; the system also
 * releases the lock after a crash.
 */
public final class Autosave implements AutoCloseable {

    /** System property for a different root directory (e.g. in tests). */
    public static final String ROOT_PROPERTY = "familytreeviewer.autosave";

    static final String PROPERTIES = "autosave.properties";
    static final String LOCK = "autosave.lock";
    /** Inputs of a person edit dialog that was open when the program ended (crash), see {@link #writeDraft}. */
    static final String DRAFT = "edit-draft.properties";

    private static final String KEY_SOURCE = "source";
    private static final String KEY_UNSAVED = "unsaved";
    private static final String KEY_CHANGED = "changed";

    /**
     * Unsaved changes from an earlier session.
     *
     * @param changedAt time of the last change (or of the last input in the edit dialog)
     * @param savedAt   time the file was last saved
     * @param unsaved   the chronicle itself has unsaved changes
     * @param draft     a person edit dialog was open (its inputs can be restored)
     */
    public record Recovery(Path dir, Instant changedAt, Instant savedAt, boolean unsaved, boolean draft) {
    }

    private final Path dir;
    private final FileChannel channel;
    private final FileLock lock;

    private Autosave(Path dir, FileChannel channel, FileLock lock) {
        this.dir = dir;
        this.channel = channel;
        this.lock = lock;
    }

    /** {@code %LOCALAPPDATA%\FamilyTreeViewer\autosave} (or the system property {@link #ROOT_PROPERTY}). */
    static Path defaultRoot() {
        String configured = System.getProperty(ROOT_PROPERTY);
        if (configured != null && !configured.isBlank()) {
            return Path.of(configured);
        }
        String localAppData = System.getenv("LOCALAPPDATA");
        Path base = localAppData != null && !localAppData.isBlank()
                ? Path.of(localAppData) : Path.of(System.getProperty("user.home"), "AppData", "Local");
        return base.resolve("FamilyTreeViewer").resolve("autosave");
    }

    /**
     * Looks for unsaved changes to {@code source} that are newer than the saved file. Leftovers
     * without such changes (for this or another file) are deleted on the way.
     *
     * @throws IOException if the file is already open in another program window
     */
    public static Optional<Recovery> find(Path root, Path source) throws IOException {
        Path absolute = source.toAbsolutePath().normalize();
        Recovery found = null;
        for (Path dir : directories(root)) {
            Autosave autosave = tryLock(dir);
            Properties props = readProperties(dir);
            boolean matches = props != null && samePath(props.getProperty(KEY_SOURCE), absolute);
            if (autosave == null) {
                if (matches) {
                    throw new ProblemException(Problem.AUTOSAVE_ALREADY_OPEN, absolute.getFileName());
                }
                continue;
            }
            boolean unsaved = props != null && Boolean.parseBoolean(props.getProperty(KEY_UNSAVED));
            Instant changedAt = props == null ? null : parseInstant(props.getProperty(KEY_CHANGED));
            Instant savedAt = Files.exists(absolute) ? Files.getLastModifiedTime(absolute).toInstant() : null;
            boolean newer = unsaved && changedAt != null && (savedAt == null || changedAt.isAfter(savedAt));
            Path draft = dir.resolve(DRAFT);
            boolean hasDraft = props != null && Files.isRegularFile(draft);
            if (matches && (newer || hasDraft) && found == null) {
                Instant draftAt = hasDraft ? Files.getLastModifiedTime(draft).toInstant() : null;
                Instant last = changedAt == null || draftAt != null && draftAt.isAfter(changedAt) ? draftAt : changedAt;
                found = new Recovery(dir, last, savedAt, newer, hasDraft);
                autosave.release();
            } else if (!unsaved && !hasDraft || matches) {
                // Nothing to restore, or outdated for this file (the file was saved afterwards)
                autosave.close();
            } else {
                // Unsaved changes to another file: keep them for the next time that file is opened
                autosave.release();
            }
        }
        return Optional.ofNullable(found);
    }

    /** Discards a recovery for good (deletes its directory). */
    public static void discard(Recovery recovery) {
        Autosave autosave = tryLock(recovery.dir());
        if (autosave != null) {
            autosave.close();
        }
    }

    /** Creates a new, empty directory and locks it. */
    static Autosave create(Path root) throws IOException {
        Path dir = root.resolve(UUID.randomUUID().toString());
        Files.createDirectories(dir);
        Autosave autosave = tryLock(dir);
        if (autosave == null) {
            throw new ProblemException(Problem.AUTOSAVE_LOCK_FAILED, dir);
        }
        return autosave;
    }

    /** Takes over the directory of a {@link Recovery}. */
    static Autosave resume(Recovery recovery) throws IOException {
        Autosave autosave = tryLock(recovery.dir());
        if (autosave == null) {
            throw new ProblemException(Problem.AUTOSAVE_RECOVERY_OPEN);
        }
        return autosave;
    }

    Path dir() {
        return dir;
    }

    /**
     * Unsaved new chronicles (never saved to a file) from earlier sessions, newest first; leftovers of new
     * chronicles without content are deleted on the way. Directories in use by an open window are skipped.
     */
    public static List<Recovery> findNew(Path root) throws IOException {
        List<Recovery> found = new ArrayList<>();
        for (Path dir : directories(root)) {
            Properties props = readProperties(dir);
            if (props == null || !props.getProperty(KEY_SOURCE, "-").isEmpty()) {
                continue; // belongs to a file (or is unreadable): handled when that file is opened
            }
            Autosave autosave = tryLock(dir);
            if (autosave == null) {
                continue;
            }
            boolean unsaved = Boolean.parseBoolean(props.getProperty(KEY_UNSAVED));
            Instant changedAt = parseInstant(props.getProperty(KEY_CHANGED));
            boolean hasDraft = Files.isRegularFile(dir.resolve(DRAFT));
            if ((unsaved || hasDraft) && changedAt != null) {
                found.add(new Recovery(dir, changedAt, null, unsaved, hasDraft));
                autosave.release();
            } else {
                autosave.close(); // a new chronicle that stayed empty
            }
        }
        found.sort(Comparator.comparing(Recovery::changedAt).reversed());
        return found;
    }

    /**
     * Records which file the directory belongs to and whether it contains unsaved changes.
     *
     * @param source  the file, or {@code null} for a new chronicle not saved yet
     * @param unsaved {@code true} if the content differs from the saved file
     */
    void update(Path source, boolean unsaved) throws IOException {
        Properties props = new Properties();
        props.setProperty(KEY_SOURCE, source == null ? "" : source.toAbsolutePath().normalize().toString());
        props.setProperty(KEY_UNSAVED, String.valueOf(unsaved));
        props.setProperty(KEY_CHANGED, String.valueOf(Instant.now().toEpochMilli()));
        Path temp = dir.resolve(PROPERTIES + ".tmp");
        try (OutputStream out = Files.newOutputStream(temp)) {
            props.store(out, "FamilyTreeViewer - autosave");
        }
        moveReplacing(temp, dir.resolve(PROPERTIES));
    }

    /** Saves the inputs of the open person edit dialog (replacing the previous ones). */
    void writeDraft(Map<String, String> values) throws IOException {
        Properties props = new Properties();
        props.putAll(values);
        Path temp = dir.resolve(DRAFT + ".tmp");
        try (Writer out = Files.newBufferedWriter(temp, StandardCharsets.UTF_8)) {
            props.store(out, "FamilyTreeViewer - edit dialog");
        }
        moveReplacing(temp, dir.resolve(DRAFT));
    }

    /** The saved inputs of an edit dialog, or empty if there are none (or they cannot be read). */
    Optional<Map<String, String>> readDraft() {
        Path file = dir.resolve(DRAFT);
        if (!Files.isRegularFile(file)) {
            return Optional.empty();
        }
        Properties props = new Properties();
        try (Reader in = Files.newBufferedReader(file, StandardCharsets.UTF_8)) {
            props.load(in);
        } catch (IOException | IllegalArgumentException e) {
            Log.warn("file", "Draft of the edit dialog not readable: " + e.getClass().getSimpleName());
            return Optional.empty();
        }
        Map<String, String> values = new HashMap<>();
        props.stringPropertyNames().forEach(k -> values.put(k, props.getProperty(k)));
        return Optional.of(values);
    }

    void deleteDraft() throws IOException {
        Files.deleteIfExists(dir.resolve(DRAFT));
    }

    /** Releases the lock but keeps the directory (e.g. when opening failed). */
    void release() {
        try {
            if (lock.isValid()) {
                lock.release();
            }
            channel.close();
        } catch (IOException e) {
            // The lock ends with the program at the latest.
            Log.debug("file", "Lock of the working copy not released: " + e.getMessage());
        }
    }

    /** Releases the lock and deletes the directory with its content. */
    @Override
    public void close() {
        release();
        deleteRecursively(dir);
    }

    /** Replaces {@code target} atomically (if the file system allows it). */
    static void moveReplacing(Path source, Path target) throws IOException {
        try {
            Files.move(source, target, StandardCopyOption.REPLACE_EXISTING, StandardCopyOption.ATOMIC_MOVE);
        } catch (AtomicMoveNotSupportedException e) {
            Files.move(source, target, StandardCopyOption.REPLACE_EXISTING);
        }
    }

    private static Autosave tryLock(Path dir) {
        FileChannel channel = null;
        try {
            channel = FileChannel.open(dir.resolve(LOCK), StandardOpenOption.CREATE, StandardOpenOption.WRITE);
            FileLock lock = channel.tryLock();
            if (lock != null) {
                return new Autosave(dir, channel, lock);
            }
        } catch (IOException | OverlappingFileLockException e) {
            // locked (another program window or this program)
        }
        if (channel != null) {
            try {
                channel.close();
            } catch (IOException ignored) {
                // nothing to do
            }
        }
        return null;
    }

    private static Iterable<Path> directories(Path root) throws IOException {
        if (!Files.isDirectory(root)) {
            return List.of();
        }
        List<Path> dirs = new ArrayList<>();
        try (DirectoryStream<Path> stream = Files.newDirectoryStream(root, Files::isDirectory)) {
            stream.forEach(dirs::add);
        }
        return dirs;
    }

    private static Properties readProperties(Path dir) {
        Path file = dir.resolve(PROPERTIES);
        if (!Files.isRegularFile(file)) {
            return null;
        }
        Properties props = new Properties();
        try (InputStream in = Files.newInputStream(file)) {
            props.load(in);
            return props;
        } catch (IOException | IllegalArgumentException e) {
            return null;
        }
    }

    private static boolean samePath(String stored, Path path) {
        // Windows paths are not case-sensitive.
        return stored != null && stored.equalsIgnoreCase(path.toString());
    }

    private static Instant parseInstant(String millis) {
        try {
            return millis == null ? null : Instant.ofEpochMilli(Long.parseLong(millis.trim()));
        } catch (NumberFormatException e) {
            return null;
        }
    }

    static void deleteRecursively(Path dir) {
        if (!Files.exists(dir)) {
            return;
        }
        try (Stream<Path> paths = Files.walk(dir)) {
            paths.sorted(Comparator.reverseOrder()).forEach(p -> {
                try {
                    Files.deleteIfExists(p);
                } catch (IOException e) {
                    throw new UncheckedIOException(e);
                }
            });
        } catch (IOException | UncheckedIOException e) {
            // Cleaning up is not critical; leftovers are removed the next time a file is opened.
            Log.debug("file", "Working copy not fully removed: " + e);
        }
    }
}
