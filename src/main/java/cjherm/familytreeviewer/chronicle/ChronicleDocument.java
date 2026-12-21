package cjherm.familytreeviewer.chronicle;

import cjherm.familytreeviewer.gedcom.GedcomNode;
import cjherm.familytreeviewer.gedcom.GedcomParseException;
import cjherm.familytreeviewer.gedcom.GedcomParser;
import cjherm.familytreeviewer.model.ChronicleData;
import cjherm.familytreeviewer.model.FamilyTree;
import cjherm.familytreeviewer.model.MediaItem;
import cjherm.familytreeviewer.model.MediaType;
import cjherm.familytreeviewer.problem.Problem;
import cjherm.familytreeviewer.problem.ProblemException;

import java.io.IOException;
import java.io.OutputStream;
import java.nio.file.Files;
import java.nio.file.Path;
import java.util.ArrayList;
import java.util.List;
import java.util.Locale;
import java.util.Map;
import java.util.Optional;
import java.util.Set;
import java.util.UUID;
import java.util.function.Consumer;

/**
 * An open chronicle (ZIP archive with {@code chronik.xml} and media) or an imported GEDCOM file
 * that has not been saved as a chronicle yet.
 * <p>
 * On opening, the content is unpacked into a working directory ({@link Autosave}). After every
 * change, {@link #writeWorkingCopy()} writes the state there, so it can be restored after a
 * crash. Only {@link #save()} or {@link #saveAs(Path)} transfers it into a chronicle file. GEDCOM
 * files are only created via {@link #exportGedcom}.
 * {@link #close()} removes the working directory.
 */
public final class ChronicleDocument implements AutoCloseable {

    /** File extension of the own format. */
    public static final String CHRONICLE_EXTENSION = ".chronik";
    public static final String GEDCOM_EXTENSION = ".ged";

    public enum Format {
        /** Imported GEDCOM file; becomes a chronicle on the first save. */
        GEDCOM,
        /** Own format: family tree, media and additional data. */
        CHRONICLE,
        /** New chronicle that has no file yet; becomes a chronicle on the first save ("save as"). */
        NEW
    }

    private Path file;
    private Format format;
    private final Autosave autosave;
    /** See {@link #isWrittenInThisSession}. */
    private boolean writtenInThisSession;
    private final FamilyTree tree;

    private ChronicleDocument(Path file, Format format, Autosave autosave, FamilyTree tree, ChronicleData data) {
        this.file = file;
        this.format = format;
        this.autosave = autosave;
        this.tree = tree;
        tree.getChronicleData().restoreFrom(data);
        // before any edit, so every undo step contains it; saved with the next save
        tree.ensureChronicleId(file != null ? ChronicleId.ofPath(file) : ChronicleId.random());
    }

    /**
     * The chronicle's fixed ID (see {@link ChronicleId}): the key for what this PC remembers about it (last person,
     * pages, calendar selection), so that survives moving and renaming the file.
     */
    public String getChronicleId() {
        return tree.getChronicleId();
    }

    /**
     * Looks for unsaved changes to {@code file} from an earlier session (e.g. after a crash)
     * that are newer than the saved file.
     *
     * @throws IOException if the file is already open in another window
     */
    public static Optional<Autosave.Recovery> findRecovery(Path file) throws IOException {
        return Autosave.find(Autosave.defaultRoot(), file);
    }

    /** A new, empty chronicle without a file (in its own working directory, protected like any other). */
    public static ChronicleDocument createNew() throws IOException {
        return createNew(Autosave.defaultRoot());
    }

    static ChronicleDocument createNew(Path autosaveRoot) throws IOException {
        Autosave autosave = Autosave.create(autosaveRoot);
        try {
            ChronicleDocument doc = new ChronicleDocument(null, Format.NEW, autosave, FamilyTree.of(new ArrayList<>()),
                    new ChronicleData());
            doc.writeWorkingCopy();
            return doc;
        } catch (IOException | RuntimeException e) {
            autosave.close();
            throw e;
        }
    }

    /** New chronicles that were never saved, with unsaved content from earlier sessions (crash). */
    public static List<Autosave.Recovery> findNewRecoveries() throws IOException {
        return Autosave.findNew(Autosave.defaultRoot());
    }

    /** Restores a new chronicle found by {@link #findNewRecoveries()}; it stays without a file. */
    public static ChronicleDocument restoreNew(Autosave.Recovery recovery) throws IOException {
        Autosave autosave = Autosave.resume(recovery);
        try {
            Path xml = autosave.dir().resolve(ChronicleArchive.XML_ENTRY);
            ChronicleXml.Content content = Files.exists(xml)
                    ? ChronicleXml.read(xml) : new ChronicleXml.Content(new ArrayList<>(), new ChronicleData());
            List<GedcomNode> records = content.records() == null ? new ArrayList<>() : content.records();
            ChronicleDocument doc = new ChronicleDocument(null, Format.NEW, autosave, FamilyTree.of(records),
                    content.data());
            if (recovery.unsaved()) {
                doc.tree.markUnsaved();
            }
            autosave.update(null, doc.tree.isModified());
            return doc;
        } catch (IOException | RuntimeException e) {
            autosave.release(); // do not lose the recovery
            throw e;
        }
    }

    /** Opens a chronicle or imports a GEDCOM file; the format is detected from the content. */
    public static ChronicleDocument open(Path file) throws IOException, GedcomParseException {
        return open(file, null);
    }

    /**
     * Like {@link #open(Path)}; with {@code recovery} the restored state is loaded instead.
     * It counts as unsaved.
     */
    public static ChronicleDocument open(Path file, Autosave.Recovery recovery)
            throws IOException, GedcomParseException {
        return open(file, recovery, Autosave.defaultRoot());
    }

    static ChronicleDocument open(Path file, Autosave.Recovery recovery, Path autosaveRoot)
            throws IOException, GedcomParseException {
        Path absolute = file.toAbsolutePath().normalize();
        if (recovery == null) {
            // Throws if the file is already open in another window; cleans up leftovers.
            Autosave.find(autosaveRoot, absolute);
        }
        Autosave autosave = recovery != null ? Autosave.resume(recovery) : Autosave.create(autosaveRoot);
        try {
            Path dir = autosave.dir();
            boolean chronicle = Files.exists(absolute)
                    ? ChronicleArchive.isArchive(absolute)
                    : !absolute.getFileName().toString().toLowerCase(Locale.ROOT).endsWith(GEDCOM_EXTENSION);
            if (recovery == null) {
                if (chronicle) {
                    ChronicleArchive.extract(absolute, dir);
                } else {
                    Files.copy(absolute, dir.resolve(ChronicleArchive.GEDCOM_ENTRY));
                }
            }
            Path xml = dir.resolve(ChronicleArchive.XML_ENTRY);
            ChronicleXml.Content content = Files.exists(xml)
                    ? ChronicleXml.read(xml) : new ChronicleXml.Content(null, new ChronicleData());
            List<GedcomNode> records = content.records();
            if (records == null) {
                // Imported GEDCOM file or chronicle up to format version 3
                Path ged = dir.resolve(ChronicleArchive.GEDCOM_ENTRY);
                if (!Files.isRegularFile(ged)) {
                    throw new ProblemException(Problem.CHRONICLE_NO_TREE);
                }
                records = new GedcomParser().parse(ged);
            }
            ChronicleDocument doc = new ChronicleDocument(absolute, chronicle ? Format.CHRONICLE : Format.GEDCOM,
                    autosave, FamilyTree.of(records), content.data());
            if (recovery != null && recovery.unsaved()) {
                doc.tree.markUnsaved(); // only an edit dialog draft: the chronicle is as saved
            }
            autosave.update(absolute, doc.tree.isModified());
            return doc;
        } catch (IOException | GedcomParseException | RuntimeException e) {
            if (recovery != null) {
                autosave.release(); // do not lose the recovery
            } else {
                autosave.close();
            }
            throw e;
        }
    }

    /** The file {@link #save()} writes to (the GEDCOM file for an import). */
    /** {@code null} for a {@link #isNew() new} chronicle that was not saved yet. */
    public Path getFile() {
        return file;
    }

    public Format getFormat() {
        return format;
    }

    /** {@code true} for an imported GEDCOM file that was never saved as a chronicle. */
    public boolean isImported() {
        return format == Format.GEDCOM;
    }

    /** A new chronicle without a file: saving it means "save as". */
    public boolean isNew() {
        return format == Format.NEW;
    }

    /** Working directory (also the automatic backup). */
    public Path getWorkingDirectory() {
        return autosave.dir();
    }

    public FamilyTree getTree() {
        return tree;
    }

    /** Additional data of the chronicle (initially empty for imported GEDCOM files). */
    public ChronicleData getData() {
        return tree.getChronicleData();
    }

    // --- Media -------------------------------------------------------------

    /** Like {@link #importMedia}, but for images only (e.g. for portraits). */
    public MediaItem importImage(Path source) throws IOException {
        if (MediaType.of(source.getFileName().toString()) != MediaType.IMAGE) {
            throw new ProblemException(Problem.UNSUPPORTED_IMAGE, source.getFileName());
        }
        return importMedia(source);
    }

    /**
     * Copies an image, audio or video file into the chronicle (working directory, folder
     * {@code media/}). This does not use the file yet; use {@link FamilyTree#editMedia}
     * or {@link FamilyTree#updatePerson(Person, PersonData, Set, Consumer)} for that.
     *
     * @return new medium without tags; the title is the original file name
     */
    public MediaItem importMedia(Path source) throws IOException {
        String name = source.getFileName().toString();
        int dot = name.lastIndexOf('.');
        String extension = MediaType.extension(name);
        if (MediaType.of(name) == null) {
            throw new ProblemException(Problem.UNSUPPORTED_MEDIA, name);
        }
        String relative = ChronicleArchive.MEDIA_DIR + "/" + UUID.randomUUID() + extension;
        Path target = autosave.dir().resolve(relative);
        Files.createDirectories(target.getParent());
        Files.copy(source, target);
        return new MediaItem(relative, dot > 0 ? name.substring(0, dot) : name, List.of());
    }

    /** File of a medium in the working directory. */
    public Path resolveMedia(MediaItem image) {
        Path root = autosave.dir().toAbsolutePath().normalize();
        Path path = root.resolve(image.file()).normalize();
        if (!path.startsWith(root)) {
            throw new IllegalArgumentException("Invalid media path: " + image.file());
        }
        return path;
    }

    // --- Saving ------------------------------------------------------------

    /**
     * {@code true} if there are changes not yet saved in a chronicle; an imported GEDCOM file
     * counts as unsaved until it is saved for the first time.
     */
    public boolean isModified() {
        return isImported() || tree.isModified();
    }

    /** Writes the current state into the working directory (automatic backup). */
    public void writeWorkingCopy() throws IOException {
        ChronicleXml.write(tree.getRecords(), getData(), autosave.dir().resolve(ChronicleArchive.XML_ENTRY));
        autosave.update(file, tree.isModified());
    }

    /**
     * Saves to the current chronicle file.
     *
     * @throws IllegalStateException for an imported GEDCOM file (use {@link #saveAs} then)
     */
    public void save() throws IOException {
        if (isImported() || isNew()) {
            throw new IllegalStateException("An imported GEDCOM file or a new chronicle is saved with saveAs.");
        }
        writeTo(file);
        tree.markSaved();
        autosave.update(file, false);
    }

    /**
     * Saves as a chronicle to another file; afterwards that file is the current one. A missing folder is created
     * (and removed again if saving fails).
     */
    public void saveAs(Path target) throws IOException {
        Path absolute = target.toAbsolutePath().normalize();
        Path folder = absolute.getParent();
        boolean newFolder = folder != null && !Files.isDirectory(folder);
        if (newFolder) {
            Files.createDirectories(folder);
        }
        try {
            writeTo(absolute);
        } catch (IOException | RuntimeException e) {
            if (newFolder) {
                deleteIfEmpty(folder);
            }
            throw e;
        }
        file = absolute;
        format = Format.CHRONICLE;
        tree.markSaved();
        autosave.update(file, false);
        writtenInThisSession = true;
    }

    /**
     * Saves to another file like {@link #saveAs} and then deletes the previous chronicle file, and its folder if
     * that is now empty and named like the chronicle ({@code MeineChronik1\MeineChronik1.chronik}). The new file
     * is complete before anything is deleted.
     *
     * @return {@code false} if the previous file could not be deleted (e.g. open in another program); the
     * chronicle is saved under the new name anyway
     */
    public boolean moveTo(Path target) throws IOException {
        Path previous = format == Format.CHRONICLE ? file : null;
        saveAs(target);
        if (previous == null || previous.equals(file)) {
            return true;
        }
        try {
            deleteChronicleFile(previous);
        } catch (IOException e) {
            return false;
        }
        return true;
    }

    /**
     * Deletes a chronicle file, and its folder if that is then empty and named like the chronicle
     * ({@code MeineChronik1\MeineChronik1.chronik}); a folder with other files stays. Call it only for a closed
     * chronicle.
     */
    public static void deleteChronicleFile(Path chronicle) throws IOException {
        Files.deleteIfExists(chronicle);
        Path folder = chronicle.getParent();
        String name = chronicle.getFileName().toString();
        if (folder != null && folder.getFileName() != null
                && name.equals(folder.getFileName() + CHRONICLE_EXTENSION)) {
            deleteIfEmpty(folder);
        }
    }

    private static void deleteIfEmpty(Path folder) {
        try (var entries = Files.list(folder)) {
            if (entries.findAny().isEmpty()) {
                Files.delete(folder);
            }
        } catch (IOException e) {
            // stays; it does no harm
        }
    }

    /**
     * Whether this chronicle got its file in this program start (created or saved under a new name): saving it
     * again then does not ask whether to overwrite it.
     */
    public boolean isWrittenInThisSession() {
        return writtenInThisSession;
    }

    /**
     * Exports the family tree as GEDCOM 5.5.1 (see {@link GedcomExport}). The open file stays
     * the current one, unchanged.
     *
     * @param withMedia copy the media into a folder next to the file and link them
     */
    public GedcomExport.Result exportGedcom(Path target, boolean withMedia, GedcomExport.Words words)
            throws IOException {
        return GedcomExport.export(tree.getRecords(), getData(), this::resolveMedia, target, withMedia, words);
    }

    /** Replaces {@code target} only once the new version is completely written. */
    private void writeTo(Path target) throws IOException {
        writeWorkingCopy();
        Path temp = target.resolveSibling(target.getFileName() + ".saving");
        try {
            List<String> entries = new ArrayList<>(List.of(ChronicleArchive.XML_ENTRY));
            // Only media still in use (removed ones stay in the working directory for undo)
            getData().getMediaItems().forEach(i -> entries.add(i.file()));
            try (OutputStream out = Files.newOutputStream(temp)) {
                ChronicleArchive.create(autosave.dir(), entries, out);
            }
            Autosave.moveReplacing(temp, target);
        } finally {
            Files.deleteIfExists(temp);
        }
    }

    /** Removes the working directory. Unsaved changes are lost. */
    @Override
    public void close() {
        autosave.close();
    }

    /**
     * Saves the inputs of the open person edit dialog next to the working copy, so they can be restored after a
     * crash; {@link #deleteDraft()} when the dialog closes.
     */
    public void writeDraft(Map<String, String> values) throws IOException {
        autosave.writeDraft(values);
    }

    /** The inputs of an edit dialog that was open when the program ended (only after a restore). */
    public Optional<Map<String, String>> readDraft() {
        return autosave.readDraft();
    }

    public void deleteDraft() throws IOException {
        autosave.deleteDraft();
    }

    /** For tests only: leaves the working directory in place as after a crash. */
    void closeLikeCrash() {
        autosave.release();
    }
}
