package de.familytreeviewer.model;

import java.io.IOException;
import java.io.InputStream;
import java.io.OutputStream;
import java.io.UncheckedIOException;
import java.nio.channels.FileChannel;
import java.nio.channels.FileLock;
import java.nio.channels.OverlappingFileLockException;
import java.nio.file.AtomicMoveNotSupportedException;
import java.nio.file.DirectoryStream;
import java.nio.file.Files;
import java.nio.file.Path;
import java.nio.file.StandardCopyOption;
import java.nio.file.StandardOpenOption;
import java.time.Instant;
import java.util.ArrayList;
import java.util.Comparator;
import java.util.List;
import java.util.Optional;
import java.util.Properties;
import java.util.UUID;
import java.util.stream.Stream;

/**
 * Arbeitsverzeichnis einer geöffneten Chronik, das zugleich als automatische Sicherung dient.
 * <p>
 * Jede geöffnete Datei bekommt ein eigenes Verzeichnis unter {@link #defaultRoot()}
 * ({@code %LOCALAPPDATA%\FamilyTreeViewer\autosave\<zufällige Kennung>}). Darin liegen
 * {@code chronik.xml} (nach jeder Änderung neu geschrieben) und die Mediendateien (nur einmal
 * kopiert) sowie {@code autosave.properties} mit der zugehörigen Datei, ob es ungespeicherte
 * Änderungen gibt und wann zuletzt geändert wurde.
 * <p>
 * Beim normalen Schließen wird das Verzeichnis gelöscht. Bleibt es nach einem Absturz mit
 * ungespeicherten Änderungen liegen, bietet {@link #find} beim nächsten Öffnen der Datei die
 * Wiederherstellung an. Eine Sperrdatei verhindert, dass zwei Programmfenster dieselbe Datei
 * gleichzeitig bearbeiten; das System gibt die Sperre auch nach einem Absturz frei.
 */
public final class Autosave implements AutoCloseable {

    /** Systemeigenschaft für ein anderes Wurzelverzeichnis (z. B. in Tests). */
    public static final String ROOT_PROPERTY = "familytreeviewer.autosave";

    static final String PROPERTIES = "autosave.properties";
    static final String LOCK = "autosave.lock";

    private static final String KEY_SOURCE = "source";
    private static final String KEY_UNSAVED = "unsaved";
    private static final String KEY_CHANGED = "changed";

    /**
     * Ungespeicherte Änderungen aus einer früheren Sitzung.
     *
     * @param changedAt Zeitpunkt der letzten Änderung
     * @param savedAt   Zeitpunkt, zu dem die Datei zuletzt gespeichert wurde
     */
    public record Recovery(Path dir, Instant changedAt, Instant savedAt) {
    }

    private final Path dir;
    private final FileChannel channel;
    private final FileLock lock;

    private Autosave(Path dir, FileChannel channel, FileLock lock) {
        this.dir = dir;
        this.channel = channel;
        this.lock = lock;
    }

    /** {@code %LOCALAPPDATA%\FamilyTreeViewer\autosave} (bzw. die Systemeigenschaft {@link #ROOT_PROPERTY}). */
    public static Path defaultRoot() {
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
     * Sucht ungespeicherte Änderungen an {@code source}, die neuer sind als die gespeicherte
     * Datei. Überreste ohne solche Änderungen (zu dieser oder einer anderen Datei) werden dabei
     * gelöscht.
     *
     * @throws IOException wenn die Datei bereits in einem anderen Programmfenster geöffnet ist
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
                    throw new IOException("„" + absolute.getFileName() + "“ ist bereits in einem anderen "
                            + "Fenster von FamilyTreeViewer geöffnet.");
                }
                continue;
            }
            boolean unsaved = props != null && Boolean.parseBoolean(props.getProperty(KEY_UNSAVED));
            Instant changedAt = props == null ? null : parseInstant(props.getProperty(KEY_CHANGED));
            Instant savedAt = Files.exists(absolute) ? Files.getLastModifiedTime(absolute).toInstant() : null;
            if (matches && unsaved && changedAt != null && found == null
                    && (savedAt == null || changedAt.isAfter(savedAt))) {
                found = new Recovery(dir, changedAt, savedAt);
                autosave.release();
            } else if (!unsaved || matches) {
                // Nichts zu retten, oder für diese Datei veraltet (die Datei wurde danach gespeichert)
                autosave.close();
            } else {
                // Ungespeicherte Änderungen an einer anderen Datei: für deren nächstes Öffnen aufheben
                autosave.release();
            }
        }
        return Optional.ofNullable(found);
    }

    /** Verwirft eine Wiederherstellung endgültig (löscht ihr Verzeichnis). */
    public static void discard(Recovery recovery) {
        Autosave autosave = tryLock(recovery.dir());
        if (autosave != null) {
            autosave.close();
        }
    }

    /** Legt ein neues, leeres Verzeichnis an und sperrt es. */
    static Autosave create(Path root) throws IOException {
        Path dir = root.resolve(UUID.randomUUID().toString());
        Files.createDirectories(dir);
        Autosave autosave = tryLock(dir);
        if (autosave == null) {
            throw new IOException("Arbeitsverzeichnis konnte nicht gesperrt werden: " + dir);
        }
        return autosave;
    }

    /** Übernimmt das Verzeichnis einer {@link Recovery}. */
    static Autosave resume(Recovery recovery) throws IOException {
        Autosave autosave = tryLock(recovery.dir());
        if (autosave == null) {
            throw new IOException("Die Wiederherstellung ist bereits in einem anderen Fenster geöffnet.");
        }
        return autosave;
    }

    Path dir() {
        return dir;
    }

    /**
     * Hält fest, zu welcher Datei das Verzeichnis gehört und ob es ungespeicherte Änderungen enthält.
     *
     * @param unsaved {@code true}, wenn der Inhalt nicht der gespeicherten Datei entspricht
     */
    void update(Path source, boolean unsaved) throws IOException {
        Properties props = new Properties();
        props.setProperty(KEY_SOURCE, source.toAbsolutePath().normalize().toString());
        props.setProperty(KEY_UNSAVED, String.valueOf(unsaved));
        props.setProperty(KEY_CHANGED, String.valueOf(Instant.now().toEpochMilli()));
        Path temp = dir.resolve(PROPERTIES + ".tmp");
        try (OutputStream out = Files.newOutputStream(temp)) {
            props.store(out, "FamilyTreeViewer – automatische Sicherung");
        }
        moveReplacing(temp, dir.resolve(PROPERTIES));
    }

    /** Gibt die Sperre frei, lässt das Verzeichnis aber stehen (z. B. wenn das Öffnen scheiterte). */
    void release() {
        try {
            if (lock.isValid()) {
                lock.release();
            }
            channel.close();
        } catch (IOException e) {
            // Die Sperre endet spätestens mit dem Programm.
        }
    }

    /** Gibt die Sperre frei und löscht das Verzeichnis samt Inhalt. */
    @Override
    public void close() {
        release();
        deleteRecursively(dir);
    }

    /** Ersetzt {@code target} atomar (sofern das Dateisystem es erlaubt). */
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
            // gesperrt (anderes Programmfenster oder dieses Programm)
        }
        if (channel != null) {
            try {
                channel.close();
            } catch (IOException ignored) {
                // nichts zu tun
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
        // Windows unterscheidet bei Pfaden nicht zwischen Groß- und Kleinschreibung.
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
            // Aufräumen ist nicht kritisch; Reste werden beim nächsten Öffnen entfernt.
        }
    }
}
