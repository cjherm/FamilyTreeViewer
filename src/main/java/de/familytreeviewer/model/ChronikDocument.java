package de.familytreeviewer.model;

import de.familytreeviewer.chronik.ChronikArchive;
import de.familytreeviewer.chronik.ChronikXml;
import de.familytreeviewer.gedcom.GedcomNode;
import de.familytreeviewer.gedcom.GedcomParseException;
import de.familytreeviewer.gedcom.GedcomParser;

import java.io.IOException;
import java.io.OutputStream;
import java.nio.file.Files;
import java.nio.file.Path;
import java.util.ArrayList;
import java.util.List;
import java.util.Locale;
import java.util.Optional;
import java.util.Set;
import java.util.UUID;
import java.util.function.Consumer;

/**
 * Eine geöffnete Chronik (ZIP-Archiv mit {@code chronik.xml} und Medien) oder eine importierte
 * GEDCOM-Datei, die noch nicht als Chronik gespeichert wurde.
 * <p>
 * Beim Öffnen wird der Inhalt in ein Arbeitsverzeichnis entpackt ({@link Autosave}). Nach jeder
 * Änderung schreibt {@link #writeWorkingCopy()} den Stand dorthin; so lässt er sich nach einem
 * Absturz wiederherstellen. Erst {@link #save()} oder {@link #saveAs(Path)} überträgt ihn in eine
 * Chronik-Datei. GEDCOM-Dateien entstehen nur noch per {@link #exportGedcom}.
 * {@link #close()} entfernt das Arbeitsverzeichnis.
 */
public final class ChronikDocument implements AutoCloseable {

    /** Dateiendung des eigenen Formats. */
    public static final String CHRONIK_EXTENSION = ".chronik";
    public static final String GEDCOM_EXTENSION = ".ged";

    public enum Format {
        /** Importierte GEDCOM-Datei; wird beim ersten Speichern zur Chronik. */
        GEDCOM,
        /** Eigenes Format: Stammbaum, Medien und Zusatzangaben. */
        CHRONIK
    }

    private Path file;
    private Format format;
    private final Autosave autosave;
    private final FamilyTree tree;

    private ChronikDocument(Path file, Format format, Autosave autosave, FamilyTree tree, ChronikData data) {
        this.file = file;
        this.format = format;
        this.autosave = autosave;
        this.tree = tree;
        tree.getChronikData().restoreFrom(data);
    }

    /**
     * Sucht ungespeicherte Änderungen an {@code file} aus einer früheren Sitzung (z. B. nach einem
     * Absturz), die neuer sind als die gespeicherte Datei.
     *
     * @throws IOException wenn die Datei bereits in einem anderen Fenster geöffnet ist
     */
    public static Optional<Autosave.Recovery> findRecovery(Path file) throws IOException {
        return Autosave.find(Autosave.defaultRoot(), file);
    }

    /** Öffnet eine Chronik oder importiert eine GEDCOM-Datei; das Format wird am Inhalt erkannt. */
    public static ChronikDocument open(Path file) throws IOException, GedcomParseException {
        return open(file, null);
    }

    /**
     * Wie {@link #open(Path)}; mit {@code recovery} wird stattdessen der wiederhergestellte Stand
     * geladen. Er gilt als ungespeichert.
     */
    public static ChronikDocument open(Path file, Autosave.Recovery recovery)
            throws IOException, GedcomParseException {
        return open(file, recovery, Autosave.defaultRoot());
    }

    static ChronikDocument open(Path file, Autosave.Recovery recovery, Path autosaveRoot)
            throws IOException, GedcomParseException {
        Path absolute = file.toAbsolutePath().normalize();
        if (recovery == null) {
            // Wirft, wenn die Datei schon in einem anderen Fenster offen ist; räumt Reste auf.
            Autosave.find(autosaveRoot, absolute);
        }
        Autosave autosave = recovery != null ? Autosave.resume(recovery) : Autosave.create(autosaveRoot);
        try {
            Path dir = autosave.dir();
            boolean chronik = Files.exists(absolute)
                    ? ChronikArchive.isArchive(absolute)
                    : !absolute.getFileName().toString().toLowerCase(Locale.ROOT).endsWith(GEDCOM_EXTENSION);
            if (recovery == null) {
                if (chronik) {
                    ChronikArchive.extract(absolute, dir);
                } else {
                    Files.copy(absolute, dir.resolve(ChronikArchive.GEDCOM_ENTRY));
                }
            }
            Path xml = dir.resolve(ChronikArchive.XML_ENTRY);
            ChronikXml.Content content = Files.exists(xml)
                    ? ChronikXml.read(xml) : new ChronikXml.Content(null, new ChronikData());
            List<GedcomNode> records = content.records();
            if (records == null) {
                // Importierte GEDCOM-Datei oder Chronik bis Formatversion 3
                Path ged = dir.resolve(ChronikArchive.GEDCOM_ENTRY);
                if (!Files.isRegularFile(ged)) {
                    throw new IOException("Keine gültige Chronik: Der Stammbaum fehlt.");
                }
                records = new GedcomParser().parse(ged);
            }
            ChronikDocument doc = new ChronikDocument(absolute, chronik ? Format.CHRONIK : Format.GEDCOM,
                    autosave, FamilyTree.of(records), content.data());
            if (recovery != null) {
                doc.tree.markUnsaved();
            }
            autosave.update(absolute, doc.tree.isModified());
            return doc;
        } catch (IOException | GedcomParseException | RuntimeException e) {
            if (recovery != null) {
                autosave.release(); // Wiederherstellung nicht verlieren
            } else {
                autosave.close();
            }
            throw e;
        }
    }

    /** Die Datei, in die {@link #save()} schreibt (bei einem Import die GEDCOM-Datei). */
    public Path getFile() {
        return file;
    }

    public Format getFormat() {
        return format;
    }

    /** {@code true} bei einer importierten GEDCOM-Datei, die noch nie als Chronik gespeichert wurde. */
    public boolean isImported() {
        return format == Format.GEDCOM;
    }

    /** Arbeitsverzeichnis (zugleich automatische Sicherung). */
    public Path getWorkingDirectory() {
        return autosave.dir();
    }

    public FamilyTree getTree() {
        return tree;
    }

    /** Zusatzangaben der Chronik (bei importierten GEDCOM-Dateien anfangs leer). */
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
        Path target = autosave.dir().resolve(relative);
        Files.createDirectories(target.getParent());
        Files.copy(source, target);
        return new ChronikImage(relative, dot > 0 ? name.substring(0, dot) : name, List.of());
    }

    /** Datei eines Mediums im Arbeitsverzeichnis. */
    public Path resolveImage(ChronikImage image) {
        Path root = autosave.dir().toAbsolutePath().normalize();
        Path path = root.resolve(image.file()).normalize();
        if (!path.startsWith(root)) {
            throw new IllegalArgumentException("Ungültiger Medienpfad: " + image.file());
        }
        return path;
    }

    // --- Speichern ------------------------------------------------------------

    /**
     * {@code true}, wenn es Änderungen gibt, die noch nicht in einer Chronik gespeichert sind;
     * eine importierte GEDCOM-Datei gilt bis zum ersten Speichern als ungespeichert.
     */
    public boolean isModified() {
        return isImported() || tree.isModified();
    }

    /** Schreibt den aktuellen Stand in das Arbeitsverzeichnis (automatische Sicherung). */
    public void writeWorkingCopy() throws IOException {
        ChronikXml.write(tree.getRecords(), getData(), autosave.dir().resolve(ChronikArchive.XML_ENTRY));
        autosave.update(file, tree.isModified());
    }

    /**
     * Speichert in die aktuelle Chronik-Datei.
     *
     * @throws IllegalStateException bei einer importierten GEDCOM-Datei (dann {@link #saveAs})
     */
    public void save() throws IOException {
        if (isImported()) {
            throw new IllegalStateException("Eine importierte GEDCOM-Datei wird mit saveAs als Chronik gespeichert.");
        }
        writeTo(file);
        tree.markSaved();
        autosave.update(file, false);
    }

    /** Speichert als Chronik in eine andere Datei; danach ist diese die aktuelle Datei. */
    public void saveAs(Path target) throws IOException {
        Path absolute = target.toAbsolutePath().normalize();
        writeTo(absolute);
        file = absolute;
        format = Format.CHRONIK;
        tree.markSaved();
        autosave.update(file, false);
    }

    /**
     * Exportiert den Stammbaum als GEDCOM 5.5.1 (siehe {@link GedcomExport}). Die geöffnete
     * Datei bleibt dabei unverändert die aktuelle.
     *
     * @param withMedia Medien in einen Ordner neben der Datei kopieren und verknüpfen
     */
    public GedcomExport.Result exportGedcom(Path target, boolean withMedia) throws IOException {
        return GedcomExport.export(tree.getRecords(), getData(), this::resolveImage, target, withMedia);
    }

    /** Ersetzt {@code target} erst, wenn die neue Fassung vollständig geschrieben ist. */
    private void writeTo(Path target) throws IOException {
        writeWorkingCopy();
        Path temp = target.resolveSibling(target.getFileName() + ".saving");
        try {
            List<String> entries = new ArrayList<>(List.of(ChronikArchive.XML_ENTRY));
            // Nur Medien, die noch verwendet werden (entfernte bleiben für Rückgängig im Arbeitsverzeichnis)
            getData().getImages().forEach(i -> entries.add(i.file()));
            try (OutputStream out = Files.newOutputStream(temp)) {
                ChronikArchive.create(autosave.dir(), entries, out);
            }
            Autosave.moveReplacing(temp, target);
        } finally {
            Files.deleteIfExists(temp);
        }
    }

    /** Entfernt das Arbeitsverzeichnis. Ungespeicherte Änderungen gehen dabei verloren. */
    @Override
    public void close() {
        autosave.close();
    }

    /** Nur für Tests: lässt das Arbeitsverzeichnis stehen wie nach einem Absturz. */
    void closeLikeCrash() {
        autosave.release();
    }
}
