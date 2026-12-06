package de.familytreeviewer.model;

import de.familytreeviewer.gedcom.GedcomParseException;
import de.familytreeviewer.gedcom.GedcomWriter;

import java.io.IOException;
import java.io.UncheckedIOException;
import java.nio.file.AtomicMoveNotSupportedException;
import java.nio.file.Files;
import java.nio.file.Path;
import java.nio.file.StandardCopyOption;
import java.util.Comparator;
import java.util.stream.Stream;

/**
 * Eine geöffnete GEDCOM-Datei.
 * <p>
 * Beim Öffnen wird eine Arbeitskopie im temporären Verzeichnis angelegt. Alle Änderungen
 * werden dorthin geschrieben ({@link #writeWorkingCopy()}); erst {@link #save()} überträgt
 * sie in die Originaldatei. {@link #close()} entfernt die Arbeitskopie wieder.
 */
public final class GedcomFile implements AutoCloseable {

    private Path original;
    private final Path workingDir;
    private final Path workingCopy;
    private final FamilyTree tree;

    private GedcomFile(Path original, Path workingDir, Path workingCopy, FamilyTree tree) {
        this.original = original;
        this.workingDir = workingDir;
        this.workingCopy = workingCopy;
        this.tree = tree;
    }

    public static GedcomFile open(Path original) throws IOException, GedcomParseException {
        Path absolute = original.toAbsolutePath();
        Path dir = Files.createTempDirectory("FamilyTreeViewer-");
        try {
            Path copy = dir.resolve(absolute.getFileName());
            Files.copy(absolute, copy);
            return new GedcomFile(absolute, dir, copy, FamilyTree.load(copy));
        } catch (IOException | GedcomParseException | RuntimeException e) {
            deleteRecursively(dir);
            throw e;
        }
    }

    public Path getOriginal() {
        return original;
    }

    public Path getWorkingCopy() {
        return workingCopy;
    }

    public FamilyTree getTree() {
        return tree;
    }

    /** {@code true}, wenn es Änderungen gibt, die noch nicht im Original gespeichert sind. */
    public boolean isModified() {
        return tree.isModified();
    }

    /** Schreibt den aktuellen Stand in die Arbeitskopie. */
    public void writeWorkingCopy() throws IOException {
        new GedcomWriter().write(tree.getRecords(), workingCopy);
    }

    /**
     * Speichert den aktuellen Stand in die Originaldatei. Das Original wird erst ersetzt,
     * wenn die neue Fassung vollständig geschrieben ist.
     */
    public void save() throws IOException {
        writeTo(original);
        tree.markSaved();
    }

    /**
     * Speichert den aktuellen Stand in eine andere Datei. Danach gilt diese als Original,
     * d. h. weitere {@link #save()}-Aufrufe schreiben dorthin.
     */
    public void saveAs(Path target) throws IOException {
        Path absolute = target.toAbsolutePath();
        writeTo(absolute);
        original = absolute;
        tree.markSaved();
    }

    /** Ersetzt {@code target} erst, wenn die neue Fassung vollständig geschrieben ist. */
    private void writeTo(Path target) throws IOException {
        writeWorkingCopy();
        Path temp = target.resolveSibling(target.getFileName() + ".saving");
        Files.copy(workingCopy, temp, StandardCopyOption.REPLACE_EXISTING);
        try {
            Files.move(temp, target, StandardCopyOption.REPLACE_EXISTING, StandardCopyOption.ATOMIC_MOVE);
        } catch (AtomicMoveNotSupportedException e) {
            Files.move(temp, target, StandardCopyOption.REPLACE_EXISTING);
        } finally {
            Files.deleteIfExists(temp);
        }
    }

    /** Entfernt die Arbeitskopie. Ungespeicherte Änderungen gehen dabei verloren. */
    @Override
    public void close() {
        deleteRecursively(workingDir);
    }

    private static void deleteRecursively(Path dir) {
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
            // Aufräumen ist nicht kritisch; das Temp-Verzeichnis leert das System selbst.
        }
    }
}
