package de.familytreeviewer.model;

import de.familytreeviewer.chronik.ChronikArchive;
import de.familytreeviewer.chronik.ChronikXml;
import de.familytreeviewer.gedcom.GedcomParseException;
import de.familytreeviewer.gedcom.GedcomWriter;

import java.io.IOException;
import java.io.OutputStream;
import java.io.UncheckedIOException;
import java.nio.file.AtomicMoveNotSupportedException;
import java.nio.file.Files;
import java.nio.file.Path;
import java.nio.file.StandardCopyOption;
import java.util.ArrayList;
import java.util.Comparator;
import java.util.List;
import java.util.Set;
import java.util.UUID;
import java.util.function.Consumer;
import java.util.stream.Stream;

/**
 * Eine geöffnete Datei: entweder eine reine GEDCOM-Datei oder eine Chronik
 * (ZIP-Archiv mit GEDCOM, {@code chronik.xml} und Medien).
 * <p>
 * Beim Öffnen wird der Inhalt in ein Arbeitsverzeichnis im temporären Ordner kopiert bzw.
 * entpackt. Alle Änderungen werden dorthin geschrieben ({@link #writeWorkingCopy()}); erst
 * {@link #save()} oder {@link #saveAs(Path, Format)} überträgt sie in eine Datei.
 * {@link #close()} entfernt das Arbeitsverzeichnis wieder.
 */
public final class ChronikDocument implements AutoCloseable {

    /** Dateiendung des eigenen Formats. */
    public static final String CHRONIK_EXTENSION = ".chronik";
    public static final String GEDCOM_EXTENSION = ".ged";

    public enum Format {
        /** Reine GEDCOM-Datei: nur der Stammbaum. */
        GEDCOM,
        /** Eigenes Format: Stammbaum plus Zusatzangaben und Medien. */
        CHRONIK
    }

    private Path file;
    private Format format;
    private final Path workingDir;
    private final FamilyTree tree;

    private ChronikDocument(Path file, Format format, Path workingDir, FamilyTree tree, ChronikData data) {
        this.file = file;
        this.format = format;
        this.workingDir = workingDir;
        this.tree = tree;
        tree.getChronikData().restoreFrom(data);
    }

    /** Öffnet eine GEDCOM-Datei oder eine Chronik; das Format wird am Inhalt erkannt. */
    public static ChronikDocument open(Path file) throws IOException, GedcomParseException {
        Path absolute = file.toAbsolutePath();
        Path dir = Files.createTempDirectory("FamilyTreeViewer-");
        try {
            Path ged = dir.resolve(ChronikArchive.GEDCOM_ENTRY);
            if (ChronikArchive.isArchive(absolute)) {
                ChronikArchive.extract(absolute, dir);
                Path xml = dir.resolve(ChronikArchive.XML_ENTRY);
                ChronikData data = Files.exists(xml) ? ChronikXml.read(xml) : new ChronikData();
                return new ChronikDocument(absolute, Format.CHRONIK, dir, FamilyTree.load(ged), data);
            }
            Files.copy(absolute, ged);
            return new ChronikDocument(absolute, Format.GEDCOM, dir, FamilyTree.load(ged), new ChronikData());
        } catch (IOException | GedcomParseException | RuntimeException e) {
            deleteRecursively(dir);
            throw e;
        }
    }

    /** Die Datei, in die {@link #save()} schreibt. */
    public Path getFile() {
        return file;
    }

    public Format getFormat() {
        return format;
    }

    /** Arbeitskopie der GEDCOM-Daten. */
    public Path getWorkingCopy() {
        return workingDir.resolve(ChronikArchive.GEDCOM_ENTRY);
    }

    public FamilyTree getTree() {
        return tree;
    }

    /** Zusatzangaben der Chronik (bei GEDCOM-Dateien anfangs leer). */
    public ChronikData getData() {
        return tree.getChronikData();
    }

    // --- Medien -------------------------------------------------------------

    /** Wie {@link #importMedia}, aber nur für Bilder (z. B. für Porträts). */
    public ChronikImage importImage(Path source) throws IOException {
        if (MediaType.of(source.getFileName().toString()) != MediaType.IMAGE) {
            throw new IOException("Kein unterstütztes Bildformat: " + source.getFileName());
        }
        return importMedia(source);
    }

    /**
     * Kopiert ein Bild, eine Audio- oder Videodatei in die Chronik (Arbeitsverzeichnis, Ordner
     * {@code media/}). Die Datei wird dadurch noch nicht verwendet; dafür {@link FamilyTree#editImages}
     * bzw. {@link FamilyTree#updatePerson(Person, PersonData, Set, Consumer)}.
     *
     * @return neues Medium ohne Markierungen; Titel ist der ursprüngliche Dateiname
     */
    public ChronikImage importMedia(Path source) throws IOException {
        String name = source.getFileName().toString();
        int dot = name.lastIndexOf('.');
        String extension = MediaType.extension(name);
        if (MediaType.of(name) == null) {
            throw new IOException("Kein unterstütztes Medienformat: " + name);
        }
        String relative = ChronikArchive.MEDIA_DIR + "/" + UUID.randomUUID() + extension;
        Path target = workingDir.resolve(relative);
        Files.createDirectories(target.getParent());
        Files.copy(source, target);
        return new ChronikImage(relative, dot > 0 ? name.substring(0, dot) : name, List.of());
    }

    /** Datei eines Bildes im Arbeitsverzeichnis. */
    public Path resolveImage(ChronikImage image) {
        Path root = workingDir.toAbsolutePath().normalize();
        Path path = root.resolve(image.file()).normalize();
        if (!path.startsWith(root)) {
            throw new IllegalArgumentException("Ungültiger Bildpfad: " + image.file());
        }
        return path;
    }

    /**
     * {@code true}, wenn beim Speichern als GEDCOM Informationen verloren gingen:
     * das Dokument ist eine Chronik oder hat Zusatzangaben.
     */
    public boolean hasChronikContent() {
        return format == Format.CHRONIK || !getData().isEmpty();
    }

    /** {@code true}, wenn es Änderungen gibt, die noch nicht in der Datei gespeichert sind. */
    public boolean isModified() {
        return tree.isModified();
    }

    /** Schreibt den aktuellen Stand in das Arbeitsverzeichnis. */
    public void writeWorkingCopy() throws IOException {
        new GedcomWriter().write(tree.getRecords(), getWorkingCopy());
        ChronikXml.write(getData(), workingDir.resolve(ChronikArchive.XML_ENTRY));
    }

    /** Speichert in die aktuelle Datei im aktuellen Format. */
    public void save() throws IOException {
        writeTo(file, format);
        tree.markSaved();
    }

    /**
     * Speichert in eine andere Datei; danach ist diese die aktuelle Datei.
     * Beim Speichern als {@link Format#GEDCOM} werden die Zusatzangaben verworfen, da sie
     * in der gespeicherten Datei nicht mehr enthalten sind.
     */
    public void saveAs(Path target, Format targetFormat) throws IOException {
        Path absolute = target.toAbsolutePath();
        writeTo(absolute, targetFormat);
        if (targetFormat == Format.GEDCOM) {
            // Bilddateien bleiben im Arbeitsverzeichnis, damit Rückgängig sie wiederherstellen kann.
            getData().clear();
        }
        file = absolute;
        format = targetFormat;
        tree.markSaved();
    }

    /** Ersetzt {@code target} erst, wenn die neue Fassung vollständig geschrieben ist. */
    private void writeTo(Path target, Format targetFormat) throws IOException {
        writeWorkingCopy();
        Path temp = target.resolveSibling(target.getFileName() + ".saving");
        try {
            if (targetFormat == Format.CHRONIK) {
                List<String> entries = new ArrayList<>(
                        List.of(ChronikArchive.GEDCOM_ENTRY, ChronikArchive.XML_ENTRY));
                // Nur Bilder, die noch verwendet werden (entfernte bleiben für Rückgängig im Arbeitsverzeichnis)
                getData().getImages().forEach(i -> entries.add(i.file()));
                try (OutputStream out = Files.newOutputStream(temp)) {
                    ChronikArchive.create(workingDir, entries, out);
                }
            } else {
                Files.copy(getWorkingCopy(), temp, StandardCopyOption.REPLACE_EXISTING);
            }
            try {
                Files.move(temp, target, StandardCopyOption.REPLACE_EXISTING, StandardCopyOption.ATOMIC_MOVE);
            } catch (AtomicMoveNotSupportedException e) {
                Files.move(temp, target, StandardCopyOption.REPLACE_EXISTING);
            }
        } finally {
            Files.deleteIfExists(temp);
        }
    }

    /** Entfernt das Arbeitsverzeichnis. Ungespeicherte Änderungen gehen dabei verloren. */
    @Override
    public void close() {
        deleteRecursively(workingDir);
    }

    /** Format anhand der Dateiendung (für neue Dateien); unbekannte Endungen gelten als Chronik. */
    public static Format formatForName(String fileName) {
        return fileName.toLowerCase().endsWith(GEDCOM_EXTENSION) ? Format.GEDCOM : Format.CHRONIK;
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
