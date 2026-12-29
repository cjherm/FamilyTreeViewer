package cjherm.familytreeviewer.chronicle;

import cjherm.familytreeviewer.gedcom.GedcomNode;
import cjherm.familytreeviewer.gedcom.GedcomParseException;
import cjherm.familytreeviewer.gedcom.GedcomParser;
import cjherm.familytreeviewer.log.Log;
import cjherm.familytreeviewer.model.ChronicleData;
import cjherm.familytreeviewer.model.FamilyTree;
import cjherm.familytreeviewer.model.ImportComparison;
import cjherm.familytreeviewer.model.ImportSelection;
import cjherm.familytreeviewer.model.MediaItem;
import cjherm.familytreeviewer.model.MediaStorage;
import cjherm.familytreeviewer.model.MediaType;
import cjherm.familytreeviewer.problem.Problem;
import cjherm.familytreeviewer.problem.ProblemException;

import java.io.IOException;
import java.io.OutputStream;
import java.nio.file.Files;
import java.nio.file.InvalidPathException;
import java.nio.file.Path;
import java.util.ArrayList;
import java.util.Collection;
import java.util.HashMap;
import java.util.HashSet;
import java.util.List;
import java.util.Locale;
import java.util.Map;
import java.util.Optional;
import java.util.Objects;
import java.util.Set;
import java.util.function.BooleanSupplier;
import java.util.function.Consumer;
import java.util.stream.Stream;

/**
 * An open chronicle (ZIP archive with {@code chronik.xml}) or an imported GEDCOM file
 * that has not been saved as a chronicle yet.
 * <p>
 * Media (since format version 5): copied ones live in the folder {@code Media} next to the chronicle file
 * ({@link MediaFiles}), others stay where they are (absolute path). A medium added since the last save waits in the
 * working directory under the same relative path and goes into the media folder when saving; a medium removed and
 * saved goes from the media folder into the working directory, so undo can bring it back. Chronicles up to version 4
 * held their media inside the file: opening one moves them into the media folder ({@link #getConvertedMedia()}).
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
    /** Media of the media folder as last saved (relative paths): removed ones leave the folder when saving. */
    private Set<String> savedMedia = new HashSet<>();
    /** See {@link #getConvertedMedia()}. */
    private int convertedMedia;
    /**
     * Files this document has written or backed up: only the first overwrite of a file that existed before makes a
     * {@link Backups backup} (one per session, user's decision 2026-12-21).
     */
    private final Set<Path> backedUp = new HashSet<>();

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
            int converted = convertEmbeddedMedia(content, autosave.dir(), null);
            ChronicleDocument doc = new ChronicleDocument(null, Format.NEW, autosave, FamilyTree.of(records),
                    content.data());
            if (recovery.unsaved() || converted > 0) {
                doc.tree.markUnsaved();
            }
            doc.convertedMedia = converted;
            doc.writeWorkingCopy();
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
            Path folder = chronicle ? absolute.getParent() : null;
            int converted = convertEmbeddedMedia(content, dir, folder);
            ChronicleDocument doc = new ChronicleDocument(absolute, chronicle ? Format.CHRONICLE : Format.GEDCOM,
                    autosave, FamilyTree.of(records), content.data());
            if (recovery != null && recovery.unsaved()) {
                doc.tree.markUnsaved(); // only an edit dialog draft: the chronicle is as saved
            }
            if (converted > 0) {
                doc.tree.markUnsaved(); // the chronicle file still holds the media until it is saved
            }
            doc.convertedMedia = converted;
            if (folder != null) {
                for (MediaItem item : doc.getData().getMediaItems()) {
                    if (MediaFiles.isInMediaFolder(item.file()) && Files.exists(inside(folder, item.file()))) {
                        doc.savedMedia.add(item.file());
                    }
                }
            }
            if (converted > 0) {
                doc.writeWorkingCopy(); // the moved files must match the working copy if the program crashes
            } else {
                autosave.update(absolute, doc.tree.isModified());
            }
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

    /**
     * The medium of the chronicle or of {@code more} with the same content as the file (size and fingerprint, whatever
     * its name), so it need not be added a second time.
     *
     * @param more media imported but not yet in the chronicle
     */
    public Optional<MediaItem> findSame(Path source, Collection<MediaItem> more) throws IOException {
        MediaFiles.Info info = MediaFiles.info(source);
        return Stream.concat(getData().getMediaItems().stream(), more.stream())
                .filter(i -> info.fingerprint().equals(i.fingerprint()) && Objects.equals(i.size(), info.size()))
                .findFirst();
    }

    /** Like {@link #importMedia(Path, MediaStorage)}, but for images only (e.g. for portraits). */
    public MediaItem importImage(Path source, MediaStorage storage) throws IOException {
        if (MediaType.of(source.getFileName().toString()) != MediaType.IMAGE) {
            throw new ProblemException(Problem.UNSUPPORTED_IMAGE, source.getFileName());
        }
        return importMedia(source, storage);
    }

    /** {@link #importImage(Path, MediaStorage)} copying the file into the chronicle's media folder. */
    public MediaItem importImage(Path source) throws IOException {
        return importImage(source, MediaStorage.COPY);
    }

    /** {@link #importMedia(Path, MediaStorage)} copying the file into the chronicle's media folder. */
    public MediaItem importMedia(Path source) throws IOException {
        return importMedia(source, MediaStorage.COPY);
    }

    /**
     * Adds an image, audio or video file: {@link MediaStorage#COPY} copies it (into the working directory until the
     * next save, then into the media folder {@code Media/Photos} etc. under its own name, with {@code _2} … if the
     * name is taken); {@link MediaStorage#LINK} only remembers its absolute path. This does not use the file yet;
     * use {@link FamilyTree#editMedia} or {@link FamilyTree#updatePerson(Person, PersonData, Set, Consumer)} for that.
     *
     * @return new medium without tags, with the file's size and fingerprint; the title is the original file name
     * @throws ProblemException {@link Problem#MEDIA_ALREADY_ADDED} if a file left where it is is added twice
     */
    public MediaItem importMedia(Path source, MediaStorage storage) throws IOException {
        String name = source.getFileName().toString();
        int dot = name.lastIndexOf('.');
        String title = dot > 0 ? name.substring(0, dot) : name;
        MediaType type = MediaType.of(name);
        if (type == null) {
            throw new ProblemException(Problem.UNSUPPORTED_MEDIA, name);
        }
        MediaFiles.Info info = MediaFiles.info(source);
        if (storage == MediaStorage.LINK) {
            String path = source.toAbsolutePath().normalize().toString();
            if (getData().getMediaItem(path) != null) {
                throw new ProblemException(Problem.MEDIA_ALREADY_ADDED, name);
            }
            return new MediaItem(path, title, List.of(), info.size(), info.fingerprint());
        }
        String relative = MediaFiles.freePath(type, title, MediaType.extension(name), this::isTaken);
        Path target = inside(autosave.dir(), relative);
        Files.createDirectories(target.getParent());
        Files.copy(source, target);
        return new MediaItem(relative, title, List.of(), info.size(), info.fingerprint());
    }

    /** Whether a path in the media folder (lower case) is used by a medium or a file, here or in the media folder. */
    private boolean isTaken(String relative) {
        Path folder = folder();
        return getData().getMediaItems().stream().anyMatch(i -> i.file().toLowerCase(Locale.ROOT).equals(relative))
                || Files.exists(inside(autosave.dir(), relative))
                || folder != null && Files.exists(inside(folder, relative));
    }

    /**
     * Where a medium's file is: its absolute path, or for a copied one the working directory (added or removed since
     * the last save) or else the chronicle's media folder. The file may be missing.
     */
    public Path resolveMedia(MediaItem image) {
        String key = image.file();
        if (MediaFiles.isAbsolute(key)) {
            return Path.of(key);
        }
        Path pending = inside(autosave.dir(), key);
        Path folder = folder();
        return folder == null || Files.exists(pending) ? pending : inside(folder, key);
    }

    /** Whether a medium's file cannot be found. May be slow (network drives): call it in the background. */
    public boolean isMissing(MediaItem item) {
        try {
            return !Files.isRegularFile(resolveMedia(item));
        } catch (IllegalArgumentException e) { // also InvalidPathException: a key that is no path
            return true;
        }
    }

    /**
     * Gives a missing medium its file again ({@code found}, chosen or found by the user). A copied medium gets a copy
     * of it in its place in the media folder (in the working directory before the first save), so its key stays; a
     * medium left where it was now points to {@code found}. Only copies a file: the caller stores the returned medium
     * as an undo step if it differs from {@code item}.
     *
     * @return the medium with its (new) place and the size and fingerprint of {@code found}
     */
    public MediaItem restoreMedia(MediaItem item, Path found) throws IOException {
        MediaFiles.Info info = MediaFiles.info(found);
        if (MediaFiles.isAbsolute(item.file())) {
            return item.withFile(found.toAbsolutePath().normalize().toString(), info.size(), info.fingerprint());
        }
        Path folder = folder();
        Path target = inside(folder != null ? folder : autosave.dir(), item.file());
        Files.createDirectories(target.getParent());
        Files.copy(found, target);
        if (folder != null) {
            savedMedia.add(item.file()); // it is in the media folder now, like after a save
        }
        return item.withFile(item.file(), info.size(), info.fingerprint());
    }

    /** The folder of the chronicle file (holding the media folder), or {@code null} before the first save. */
    private Path folder() {
        return format == Format.CHRONICLE && file != null ? file.getParent() : null;
    }

    /** {@code relative} below {@code root}; never outside it (a manipulated file could contain {@code ../}). */
    private static Path inside(Path root, String relative) {
        Path base = root.toAbsolutePath().normalize();
        try {
            Path path = base.resolve(relative).normalize();
            if (path.startsWith(base) && !path.equals(base)) {
                return path;
            }
        } catch (InvalidPathException e) {
            // reported below
        }
        throw new IllegalArgumentException("Invalid media path: " + relative);
    }

    /**
     * Number of media that were inside the chronicle file (format version up to 4) and were moved into the media
     * folder when opening it; they stay in the old file until the chronicle is saved. {@code 0} otherwise.
     */
    public int getConvertedMedia() {
        return convertedMedia;
    }

    /**
     * Gives the media of an older chronicle (inside the file as {@code media/<uuid>.<ext>}) their place in the media
     * folder ({@code Media/Photos/<title>.jpg}); the files move within the working directory and go into the media
     * folder at the next save.
     *
     * @param folder the chronicle's folder (names taken there are avoided), or {@code null}
     * @return number of converted media
     */
    private static int convertEmbeddedMedia(ChronicleXml.Content content, Path dir, Path folder) throws IOException {
        if (content.version() >= 5) {
            return 0;
        }
        ChronicleData data = content.data();
        int converted = 0;
        for (MediaItem item : new ArrayList<>(data.getMediaItems())) {
            if (MediaFiles.isAbsolute(item.file()) || MediaFiles.isInMediaFolder(item.file())) {
                continue;
            }
            Path old = inside(dir, item.file());
            String name = item.title() != null ? item.title()
                    : old.getFileName().toString().replaceFirst("\\.[^.]*$", "");
            String relative = MediaFiles.freePath(item.type(), name, MediaType.extension(item.file()),
                    taken -> data.getMediaItems().stream().anyMatch(i -> i.file().toLowerCase(Locale.ROOT).equals(taken))
                            || Files.exists(inside(dir, taken))
                            || folder != null && Files.exists(inside(folder, taken)));
            Long size = null;
            String fingerprint = null;
            if (Files.isRegularFile(old)) {
                Path target = inside(dir, relative);
                Files.createDirectories(target.getParent());
                Files.move(old, target);
                MediaFiles.Info info = MediaFiles.info(target);
                size = info.size();
                fingerprint = info.fingerprint();
            }
            data.moveMediaItem(item.file(), item.withFile(relative, size, fingerprint));
            converted++;
        }
        return converted;
    }

    // --- Importing another chronicle ------------------------------------------

    /**
     * Another chronicle or GEDCOM file, read by {@link #readImport} for choosing what to import. Close it afterwards:
     * it may hold the unpacked media of an old chronicle.
     */
    public static final class ImportFile implements AutoCloseable {
        private final Path file;
        private final Path unpacked;
        private final List<GedcomNode> records;
        private final ChronicleData data;
        private final int version;

        private ImportFile(Path file, Path unpacked, List<GedcomNode> records, ChronicleData data, int version) {
            this.file = file;
            this.unpacked = unpacked;
            this.records = records;
            this.data = data;
            this.version = version;
        }

        /** The file name without extension. */
        public String name() {
            return file.getFileName().toString().replaceFirst("\\.[^.]*$", "");
        }

        /** Its persons and families compared with those of {@code tree}, to choose what to import. */
        public ImportComparison compare(FamilyTree tree) {
            return ImportComparison.of(tree, records, data);
        }

        @Override
        public void close() {
            Autosave.deleteRecursively(unpacked);
        }
    }

    /**
     * What {@link FamilyTree#importChronicle} adds to this chronicle.
     *
     * @param name    the file name without extension
     * @param targets for each medium (by its file in the other chronicle), the medium as it is to be stored here
     */
    public record Import(String name, ImportSelection selection, Map<String, MediaItem> targets) {
    }

    /**
     * Reads a chronicle (any format version) or GEDCOM file to import from it; nothing is added yet (see
     * {@link #prepareImport}). The other file is only read.
     *
     * @throws ProblemException {@link Problem#IMPORT_NO_PERSONS} if the file contains no persons
     */
    public ImportFile readImport(Path source) throws IOException, GedcomParseException {
        Path absolute = source.toAbsolutePath().normalize();
        boolean chronicle = ChronicleArchive.isArchive(absolute);
        Path tmp = Files.createTempDirectory(autosave.dir(), "import-");
        boolean read = false;
        try {
            List<GedcomNode> records;
            ChronicleData data;
            int version = ChronicleData.FORMAT_VERSION;
            if (chronicle) {
                ChronicleArchive.extract(absolute, tmp);
                Path xml = tmp.resolve(ChronicleArchive.XML_ENTRY);
                ChronicleXml.Content content = Files.exists(xml)
                        ? ChronicleXml.read(xml) : new ChronicleXml.Content(null, new ChronicleData());
                records = content.records();
                if (records == null) {
                    Path ged = tmp.resolve(ChronicleArchive.GEDCOM_ENTRY);
                    if (!Files.isRegularFile(ged)) {
                        throw new ProblemException(Problem.CHRONICLE_NO_TREE);
                    }
                    records = new GedcomParser().parse(ged);
                }
                data = content.data();
                version = content.version();
                if (version < 5) {
                    data = withFingerprints(data, tmp);
                }
            } else {
                records = new GedcomParser().parse(absolute);
                data = new ChronicleData();
            }
            if (records.stream().noneMatch(r -> r.getTag().equals("INDI"))) {
                throw new ProblemException(Problem.IMPORT_NO_PERSONS);
            }
            read = true;
            return new ImportFile(absolute, tmp, records, data, version);
        } finally {
            if (!read) {
                Autosave.deleteRecursively(tmp);
            }
        }
    }

    /** Media embedded in an old chronicle have no fingerprints yet; with them the same files here are recognised. */
    private static ChronicleData withFingerprints(ChronicleData data, Path unpacked) throws IOException {
        ChronicleData result = data.copy();
        for (MediaItem item : data.getMediaItems()) {
            Path medium;
            try {
                medium = MediaFiles.isAbsolute(item.file()) ? Path.of(item.file()) : inside(unpacked, item.file());
            } catch (IllegalArgumentException e) { // a key that is no path: left out later
                continue;
            }
            if (item.fingerprint() == null && Files.isRegularFile(medium)) {
                MediaFiles.Info info = MediaFiles.info(medium);
                result.replaceMediaItem(item.withFile(item.file(), info.size(), info.fingerprint()));
            }
        }
        return result;
    }

    /**
     * Puts the media of an import in place following this chronicle's {@link FamilyTree#getMediaStorage() media
     * setting}: copied ones wait in the working directory like added media; linked ones keep their file where it is
     * (media that were embedded in an old chronicle file have no such place and are copied). A medium whose file this
     * chronicle already has (same size and fingerprint) becomes that medium; one whose file is missing is linked to
     * where it should be, so it can be looked for later.
     *
     * @param selection what is imported (see {@link ImportComparison#select})
     * @return what to add to the tree, or {@code null} if {@code cancelled} said so
     */
    public Import prepareImport(ImportFile source, ImportSelection selection, BooleanSupplier cancelled)
            throws IOException {
        MediaStorage storage = tree.getMediaStorage();
        List<MediaItem> known = new ArrayList<>(getData().getMediaItems());
        Map<String, MediaItem> targets = new HashMap<>();
        for (MediaItem item : selection.data().getMediaItems()) {
            if (cancelled.getAsBoolean()) {
                return null;
            }
            boolean embedded = source.version < 5 && !MediaFiles.isAbsolute(item.file());
            Path medium;
            try {
                medium = MediaFiles.isAbsolute(item.file()) ? Path.of(item.file())
                        : inside(embedded ? source.unpacked : source.file.getParent(), item.file());
            } catch (IllegalArgumentException e) { // also InvalidPathException: a key that is no path
                continue;
            }
            MediaItem target = importedMedium(item, medium, embedded, storage, known);
            if (target != null) {
                targets.put(item.file(), target);
                known.add(target);
            }
        }
        return new Import(source.name(), selection, targets);
    }

    /** Where an imported medium is kept here (see {@link #prepareImport}), or {@code null} if it is left out. */
    private MediaItem importedMedium(MediaItem item, Path file, boolean embedded, MediaStorage storage,
                                     List<MediaItem> known) throws IOException {
        if (!Files.isRegularFile(file)) {
            for (MediaItem existing : known) {
                if (item.fingerprint() != null && item.fingerprint().equals(existing.fingerprint())
                        && Objects.equals(item.size(), existing.size())) {
                    return existing;
                }
            }
            return embedded ? null : item.withFile(file.toAbsolutePath().normalize().toString(), item.size(),
                    item.fingerprint());
        }
        MediaFiles.Info info = MediaFiles.info(file);
        for (MediaItem existing : known) {
            if (Objects.equals(existing.size(), info.size()) && info.fingerprint().equals(existing.fingerprint())) {
                return existing;
            }
        }
        if (storage == MediaStorage.LINK && !embedded) {
            return item.withFile(file.toAbsolutePath().normalize().toString(), info.size(), info.fingerprint());
        }
        String title = item.title() != null ? item.title()
                : file.getFileName().toString().replaceFirst("\\.[^.]*$", "");
        String relative = MediaFiles.freePath(item.type(), title, MediaType.extension(item.file()), this::isTaken);
        Path target = inside(autosave.dir(), relative);
        Files.createDirectories(target.getParent());
        Files.copy(file, target);
        return item.withFile(relative, info.size(), info.fingerprint());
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
        Set<String> previousMedia = new HashSet<>(savedMedia);
        saveAs(target);
        if (previous == null || previous.equals(file)) {
            return true;
        }
        boolean complete = true;
        Path oldFolder = previous.getParent();
        if (oldFolder != null && !oldFolder.equals(file.getParent())) {
            // the media go with it: used ones are in the new folder now, removed ones wait in the working directory
            previousMedia.addAll(savedMedia);
            for (String relative : previousMedia) {
                Path old = inside(oldFolder, relative);
                try {
                    Path pending = inside(autosave.dir(), relative);
                    if (!savedMedia.contains(relative) && !Files.exists(pending) && Files.exists(old)) {
                        Files.createDirectories(pending.getParent());
                        Files.move(old, pending);
                    } else {
                        Files.deleteIfExists(old);
                    }
                } catch (IOException e) {
                    complete = false;
                }
            }
            MediaFiles.deleteEmptyFolders(oldFolder);
        }
        Backups.move(previous, file);
        try {
            deleteChronicleFile(previous);
        } catch (IOException e) {
            return false;
        }
        return complete;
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
            MediaFiles.deleteEmptyFolders(folder);
            Backups.deleteIfEmpty(folder.resolve(Backups.FOLDER));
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

    /**
     * Copies the media into the media folder next to {@code target}, then replaces {@code target} once the new
     * version is completely written. Afterwards copies in the working directory are no longer needed, and media
     * removed from this folder's chronicle move into the working directory (for undo; deleted when it closes).
     */
    private void writeTo(Path target) throws IOException {
        writeWorkingCopy();
        backUp(target);
        Path targetFolder = target.toAbsolutePath().normalize().getParent();
        Path working = autosave.dir().toAbsolutePath().normalize();
        Set<String> inFolder = new HashSet<>();
        List<Path> copied = new ArrayList<>();
        for (MediaItem item : getData().getMediaItems()) {
            if (MediaFiles.isAbsolute(item.file())) {
                continue; // left where it is
            }
            inFolder.add(item.file());
            Path source = resolveMedia(item);
            Path dest = inside(targetFolder, item.file());
            if (source.equals(dest) || !Files.isRegularFile(source)) {
                continue; // already there, or missing
            }
            if (Files.exists(dest)) {
                if (!sameFile(dest, item, source)) {
                    throw new ProblemException(Problem.MEDIA_NAME_TAKEN, item.file());
                }
            } else {
                Files.createDirectories(dest.getParent());
                Files.copy(source, dest);
            }
            if (source.startsWith(working)) {
                copied.add(source);
            }
        }
        Path temp = target.resolveSibling(target.getFileName() + ".saving");
        try {
            try (OutputStream out = Files.newOutputStream(temp)) {
                ChronicleArchive.create(autosave.dir(), List.of(ChronicleArchive.XML_ENTRY), out);
            }
            Autosave.moveReplacing(temp, target);
        } finally {
            Files.deleteIfExists(temp);
        }
        for (Path path : copied) {
            try {
                Files.deleteIfExists(path);
            } catch (IOException e) {
                // e.g. a video still playing: stays in the working directory, which is deleted when it closes
            }
        }
        if (targetFolder.equals(folder())) {
            for (String relative : savedMedia) {
                if (inFolder.contains(relative)) {
                    continue;
                }
                try {
                    Path pending = inside(working, relative);
                    Path old = inside(targetFolder, relative);
                    if (Files.exists(old) && !Files.exists(pending)) {
                        Files.createDirectories(pending.getParent());
                        Files.move(old, pending);
                    }
                } catch (IOException e) {
                    // stays in the media folder; it does no harm
                }
            }
            MediaFiles.deleteEmptyFolders(targetFolder);
        }
        savedMedia = inFolder;
    }

    /**
     * Before the first overwrite of a file in this session: copies it into its backup folder. A file this document
     * created gets none (there was nothing before). Saving goes on if the backup fails.
     */
    private void backUp(Path target) {
        Path absolute = target.toAbsolutePath().normalize();
        if (!backedUp.add(absolute) || !Files.isRegularFile(absolute)) {
            return;
        }
        try {
            Path backup = Backups.create(absolute);
            Log.info("file", "Backup made: " + Log.path(backup));
        } catch (IOException | RuntimeException e) {
            Log.warn("file", "Backup not made, saving anyway: " + Log.path(absolute), e);
        }
    }

    /** Whether {@code existing} is the medium's file (a file of the same name in the media folder may be another). */
    private static boolean sameFile(Path existing, MediaItem item, Path source) throws IOException {
        MediaFiles.Info found = MediaFiles.info(existing);
        String expected = item.fingerprint() != null ? item.fingerprint() : MediaFiles.info(source).fingerprint();
        return found.fingerprint().equals(expected);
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
