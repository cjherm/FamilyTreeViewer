package cjherm.familytreeviewer.ui.media;

import cjherm.familytreeviewer.background.Background;
import cjherm.familytreeviewer.chronicle.ChronicleDocument;
import cjherm.familytreeviewer.chronicle.MediaFiles;
import cjherm.familytreeviewer.chronicle.MediaSearch;
import cjherm.familytreeviewer.log.Log;
import cjherm.familytreeviewer.model.ChronicleData;
import cjherm.familytreeviewer.model.EditDescription;
import cjherm.familytreeviewer.model.EditDescription.MediaChange;
import cjherm.familytreeviewer.model.FamilyTree;
import cjherm.familytreeviewer.model.MediaItem;
import cjherm.familytreeviewer.model.MediaStorage;
import cjherm.familytreeviewer.model.MediaTag;
import cjherm.familytreeviewer.model.MediaType;
import cjherm.familytreeviewer.model.Person;
import cjherm.familytreeviewer.model.Portrait;
import cjherm.familytreeviewer.problem.Problem;
import cjherm.familytreeviewer.problem.ProblemException;
import cjherm.familytreeviewer.texts.Texts;
import cjherm.familytreeviewer.ui.common.ChronicleFileChooser;
import cjherm.familytreeviewer.ui.common.Dialogs;
import cjherm.familytreeviewer.ui.common.ErrorText;
import cjherm.familytreeviewer.ui.common.MediaTiles;
import cjherm.familytreeviewer.ui.common.ProgressDialog;
import cjherm.familytreeviewer.ui.format.PersonFormat;
import cjherm.familytreeviewer.ui.person.PersonEditDialog;
import cjherm.familytreeviewer.ui.person.PersonView;
import cjherm.familytreeviewer.ui.person.PortraitView;
import javafx.application.Platform;
import javafx.scene.Cursor;
import javafx.scene.Node;
import javafx.scene.control.Alert;
import javafx.scene.control.ButtonBar;
import javafx.scene.control.ButtonType;
import javafx.scene.control.ContextMenu;
import javafx.scene.control.Label;
import javafx.scene.control.MenuItem;
import javafx.scene.control.Tooltip;
import javafx.scene.image.Image;
import javafx.scene.input.MouseButton;
import javafx.stage.Window;

import java.io.File;
import java.io.IOException;
import java.nio.file.Path;
import java.util.ArrayList;
import java.util.Comparator;
import java.util.HashSet;
import java.util.LinkedHashMap;
import java.util.List;
import java.util.Map;
import java.util.Optional;
import java.util.Set;
import java.util.function.Consumer;
import java.util.function.Supplier;
import java.util.stream.Collectors;
import java.util.stream.Stream;

/**
 * Media of an open file (images, audio, video): add, view or play, tag or link persons,
 * overview of all media, set portraits (from images only). Also provides thumbnails and the
 * portrait for the person view.
 */
public final class MediaActions implements PersonView.MediaSupport {

    /** Default crop around a tagged spot (usually a face), relative to the largest possible height. */
    private static final double TAGGED_PORTRAIT_SIZE = 0.35;
    /** Default crop without a tagged spot: a large part of the image centre. */
    private static final double UNTAGGED_PORTRAIT_SIZE = 0.8;
    /** Width of messages with a path (like the chronicle messages). */
    private static final double MESSAGE_WIDTH = 640;
    /** Most files named in the message about files that are already here. */
    private static final int MAX_KNOWN_SHOWN = 10;

    private final Window owner;
    private final ChronicleDocument file;
    private final FamilyTree tree;
    private final ImageCache cache;
    private final Supplier<List<Person>> persons;
    private final Runnable onChanged;
    private final Consumer<Person> jumpTo;
    /** Keys of the media whose file was not found at the last check ({@link #checkMissing}). */
    private Set<String> missing = Set.of();

    /**
     * @param persons   persons for the choice list when tagging (sorted)
     * @param onChanged called after every change to images
     * @param jumpTo    jumps to a person (e.g. "Zu … springen" in the image window)
     */
    public MediaActions(Window owner, ChronicleDocument file, Supplier<List<Person>> persons,
                 Runnable onChanged, Consumer<Person> jumpTo) {
        this.owner = owner;
        this.file = file;
        this.tree = file.getTree();
        this.cache = new ImageCache(file);
        this.persons = persons;
        this.onChanged = onChanged;
        this.jumpTo = jumpTo;
    }

    // --- Media section of the person view --------------------------------------

    @Override
    public List<MediaItem> mediaOf(Person person) {
        return tree.getChronicleData().getMediaOf(person.getId());
    }

    @Override
    public Image thumbnail(MediaItem image, double height) {
        return cache.thumbnail(image, height);
    }

    @Override
    public void open(List<MediaItem> images, int index) {
        jump(openMedia(owner, images, index));
    }

    /** Opens media just added to a person: they are the first choice when tagging. */
    public void openAdded(List<MediaItem> added, Person person) {
        jump(openMedia(owner, added, 0, person.getId()));
    }

    @Override
    public void addMedia(Person person) {
        jump(addMedia(owner, MediaTag.withoutPosition(person.getId())));
    }

    // --- Portrait -----------------------------------------------------------------------

    @Override
    public Node portrait(Person person, double height) {
        Portrait portrait = tree.getChronicleData().getPortrait(person.getId());
        MediaItem image = imageOf(portrait);
        PortraitView view = portraitView(portrait, image, height);
        if (image == null) {
            Tooltip.install(view, new Tooltip(Texts.get("portrait.noneTooltip")));
            return view;
        }
        view.setCursor(Cursor.HAND);
        Tooltip.install(view, new Tooltip(Texts.get("portrait.tooltip")));
        view.setOnMouseClicked(e -> {
            if (e.getButton() == MouseButton.PRIMARY) {
                List<MediaItem> images = mediaOf(person);
                int index = images.indexOf(image);
                open(index >= 0 ? images : List.of(image), Math.max(0, index));
            }
        });
        MenuItem change = new MenuItem(Texts.get("portrait.changeCrop"));
        change.setOnAction(e -> choosePortrait(owner, person.getId(), image));
        MenuItem remove = new MenuItem(Texts.get("portrait.remove"));
        remove.setOnAction(e -> removePortrait(person.getId()));
        ContextMenu menu = new ContextMenu(change, remove);
        view.setOnContextMenuRequested(e -> menu.show(view, e.getScreenX(), e.getScreenY()));
        return view;
    }

    /** Portrait for viewing only (no click, no context menu), e.g. in the calendar. */
    public Node plainPortrait(Person person, double height) {
        Portrait portrait = tree.getChronicleData().getPortrait(person.getId());
        return portraitView(portrait, imageOf(portrait), height);
    }

    /** The image a portrait is cut from, or {@code null} if there is no portrait (or its image is gone). */
    private MediaItem imageOf(Portrait portrait) {
        return portrait == null ? null : tree.getChronicleData().getMediaItem(portrait.file());
    }

    /** The portrait cut from {@code image}, or the placeholder if {@code image} is {@code null}. */
    private PortraitView portraitView(Portrait portrait, MediaItem image, double height) {
        return new PortraitView(image == null ? null : cache.portraitSource(image), portrait, height);
    }

    @Override
    public void usePortrait(Person person, MediaItem image) {
        choosePortrait(owner, person.getId(), image);
    }

    /**
     * Opens the crop dialog and sets the result as the portrait right away (own undo step;
     * the person is linked to the image if needed).
     */
    private void choosePortrait(Window window, String personId, MediaItem image) {
        cropPortrait(window, personId, image, tree.getChronicleData().getPortrait(personId)).ifPresent(portrait -> {
            if (tree.editMedia(portraitEdit(MediaChange.SET_PORTRAIT, personId), d -> d.setPortrait(portrait))) {
                onChanged.run();
            }
        });
    }

    /**
     * Crop dialog for an image. Initial crop: {@code existing} if it comes from the same image,
     * otherwise centred on the person's tagged spot, otherwise the image centre.
     *
     * @return the chosen crop, or empty on cancel or if the image does not load
     */
    private Optional<Portrait> cropPortrait(Window window, String personId, MediaItem image, Portrait existing) {
        Image full = cache.full(image);
        if (full.isError() || full.getWidth() <= 0) {
            Exception cause = full.getException() != null ? full.getException()
                    : new IOException("Image could not be loaded");
            Dialogs.failure(window, cause, "portrait.title", Texts.get("portrait.loadFailed"),
                    Texts.get("portrait.loadFailedText"), ButtonType.OK);
            return Optional.empty();
        }
        Portrait initial;
        if (existing != null && existing.file().equals(image.file())) {
            initial = existing;
        } else {
            initial = image.tags().stream()
                    .filter(t -> t.personId().equals(personId) && t.isPositioned())
                    .findFirst()
                    .map(t -> new Portrait(personId, image.file(), t.x(), t.y(), TAGGED_PORTRAIT_SIZE))
                    .orElse(new Portrait(personId, image.file(), 0.5, 0.5, UNTAGGED_PORTRAIT_SIZE));
        }
        return new PortraitCropDialog(window, PersonFormat.name(tree, personId), full, initial).showAndWait();
    }

    // --- Portrait in the edit dialog ------------------------------------------------

    /** Portrait preview and choice for "Person bearbeiten"; only applied on "OK". */
    public PersonEditDialog.PortraitSupport portraitSupport(Person person) {
        String personId = person.getId();
        return new PersonEditDialog.PortraitSupport() {
            @Override
            public Node preview(PersonEditDialog.PortraitChange change, double height) {
                Portrait portrait = change == null ? tree.getChronicleData().getPortrait(personId) : change.portrait();
                return portraitView(portrait, portrait == null ? null : sourceOf(portrait, change), height);
            }

            @Override
            public Optional<PersonEditDialog.PortraitChange> choose(Window window,
                                                                     PersonEditDialog.PortraitChange current,
                                                                     List<File> added) {
                return choosePortraitForEdit(window, person, current, added);
            }
        };
    }

    /**
     * Change to the images that applies a portrait chosen in the edit dialog
     * (for {@link FamilyTree#updatePerson}).
     */
    public static Consumer<ChronicleData> portraitEdit(Person person, PersonEditDialog.PortraitChange change) {
        return d -> {
            if (change.newImage() != null) {
                d.addOrLink(change.newImage()); // the same photo may already be here
            }
            if (change.portrait() == null) {
                d.removePortrait(person.getId());
            } else {
                d.setPortrait(change.portrait());
            }
        };
    }

    private Optional<PersonEditDialog.PortraitChange> choosePortraitForEdit(
            Window window, Person person, PersonEditDialog.PortraitChange current, List<File> added) {
        String personId = person.getId();
        ChronicleData data = tree.getChronicleData();
        Portrait shown = current == null ? data.getPortrait(personId) : current.portrait();

        List<MediaItem> own = mediaOf(person).stream().filter(MediaItem::isImage).toList();
        List<MediaItem> others = data.getMediaItems().stream()
                .filter(i -> i.isImage() && !i.shows(personId)).toList();
        File currentAdded = current != null && current.newImage() != null ? current.source() : null;
        PortraitSourceDialog.Choice choice = new PortraitSourceDialog(window, PersonFormat.fullName(person), own, others,
                added, currentAdded != null || shown == null ? null : shown.file(), currentAdded,
                i -> cache.thumbnail(i, 90)).showAndWait().orElse(null);

        if (choice instanceof PortraitSourceDialog.Remove) {
            return Optional.of(new PersonEditDialog.PortraitChange(null, null));
        }
        if (choice instanceof PortraitSourceDialog.Existing existing) {
            return cropPortrait(window, personId, existing.image(), shown)
                    .map(p -> new PersonEditDialog.PortraitChange(p, null));
        }
        if (choice instanceof PortraitSourceDialog.Added a) {
            return portraitFromFile(window, personId, a.file(), current);
        }
        if (choice instanceof PortraitSourceDialog.FromDisk) {
            File source = ChronicleFileChooser.showImageDialog(window, Texts.get("portrait.choosePhoto"));
            return source == null ? Optional.empty() : portraitFromFile(window, personId, source, current);
        }
        return Optional.empty();
    }

    /**
     * Copies an image file into the working copy (once: chosen again, the copy of {@code current} is reused) and
     * lets the user crop the portrait from it.
     */
    private Optional<PersonEditDialog.PortraitChange> portraitFromFile(Window window, String personId, File source,
                                                                      PersonEditDialog.PortraitChange current) {
        MediaItem image;
        Portrait previous = null;
        if (current != null && current.newImage() != null && source.equals(current.source())) {
            image = current.newImage();
            previous = current.portrait();
        } else {
            List<MediaItem> imported = importFiles(window, List.of(source), true);
            if (imported.isEmpty()) {
                return Optional.empty();
            }
            image = imported.get(0);
        }
        return cropPortrait(window, personId, image, previous)
                .map(p -> new PersonEditDialog.PortraitChange(p, image, source));
    }

    /** Image the portrait comes from: a newly chosen photo or an image of the chronicle. */
    private MediaItem sourceOf(Portrait portrait, PersonEditDialog.PortraitChange change) {
        if (change != null && change.newImage() != null && change.newImage().file().equals(portrait.file())) {
            return change.newImage();
        }
        return tree.getChronicleData().getMediaItem(portrait.file());
    }

    private EditDescription.Media portraitEdit(MediaChange change, String personId) {
        return EditDescription.Media.ofPerson(change, personId, tree.getPerson(personId), null);
    }

    private void removePortrait(String personId) {
        if (tree.editMedia(portraitEdit(MediaChange.REMOVE_PORTRAIT, personId), d -> d.removePortrait(personId))) {
            onChanged.run();
        }
    }

    // --- Menu ------------------------------------------------------------------------

    /** "Add media": adds media without a person and opens them for tagging. */
    public void addMedia() {
        jump(addMedia(owner));
    }

    /** "All media": overview of all media of the chronicle (for the right page of the main window). */
    public GalleryView galleryView(Consumer<Person> jumpTo) {
        return new GalleryView(tree, cache, this::openMedia, this::addMedia, jumpTo, new GalleryView.Missing() {
            @Override
            public Set<String> keys() {
                return missing;
            }

            @Override
            public void check(Runnable changed) {
                checkMissing(changed);
            }

            @Override
            public void find(Window window, MediaItem item) {
                findMissing(window, item);
            }

            @Override
            public void searchFolder(Window window) {
                File folder = ChronicleFileChooser.showSearchFolderDialog(window);
                if (folder != null) {
                    searchMissing(window, folder.toPath());
                }
            }
        });
    }

    // --- Missing media files (user's wish 2026-12-21) ----------------------------------

    /**
     * Checks in the background which media files cannot be found (a medium left where it was may have been moved,
     * or a file in the media folder deleted); calls {@code changed} on the FX thread if the result differs from the
     * last one.
     */
    void checkMissing(Runnable changed) {
        List<MediaItem> items = List.copyOf(tree.getChronicleData().getMediaItems());
        Background.run("Media check", "media", "Checking the media files failed", () -> {
            Set<String> found = new HashSet<>();
            for (MediaItem item : items) {
                if (file.isMissing(item)) {
                    found.add(item.file());
                }
            }
            Platform.runLater(() -> {
                if (!found.equals(missing)) {
                    Log.info("media", "Media files not found: " + found.size() + " of " + items.size());
                    missing = Set.copyOf(found);
                    changed.run();
                }
            });
        });
    }

    /** The media of the chronicle whose file was not found at the last check. */
    private List<MediaItem> missingMedia() {
        return tree.getChronicleData().getMediaItems().stream().filter(i -> missing.contains(i.file())).toList();
    }

    /**
     * The user looks for the file of a missing medium. A file that is not the original (other fingerprint) is only
     * used after asking. Afterwards it offers to look for the other missing media in the same folder.
     */
    private void findMissing(Window window, MediaItem item) {
        File chosen = ChronicleFileChooser.showFindMediaDialog(window,
                Texts.get("missingMedia.findTitle", MediaTiles.title(item)), item.type());
        if (chosen == null) {
            return;
        }
        try {
            MediaFiles.Info info = MediaFiles.info(chosen.toPath());
            if (item.fingerprint() != null && !item.fingerprint().equals(info.fingerprint())) {
                ButtonType use = Dialogs.button(Texts.get("missingMedia.useAnyway"), ButtonBar.ButtonData.OK_DONE);
                if (Dialogs.ask(window, Alert.AlertType.WARNING, Texts.get("missingMedia.findTitle",
                                MediaTiles.title(item)), Texts.get("missingMedia.differentHeader"),
                        Texts.get("missingMedia.differentText", chosen.getName()), use, Dialogs.cancelButton())
                        != use) {
                    return;
                }
            }
            Map<String, Path> found = Map.of(item.file(), chosen.toPath());
            Map<MediaItem, MediaItem> restored = ProgressDialog.run(window, Texts.get("missingMedia.copyTitle"),
                    Texts.get("missingMedia.copyText"), progress -> restore(List.of(item), found));
            if (restored != null) {
                apply(restored);
                Log.info("media", "Missing " + item.type() + " found by the user");
            }
        } catch (Exception e) {
            Log.warn("media", "Could not use the chosen file for a missing medium", e);
            Dialogs.error(window, e, "missingMedia.title", "missingMedia.failed");
            return;
        }
        List<MediaItem> others = missingMedia();
        if (!others.isEmpty()) {
            ButtonType search = Dialogs.button(Texts.get("missingMedia.search"), ButtonBar.ButtonData.OK_DONE);
            ButtonType skip = Dialogs.button(Texts.get("missingMedia.dontSearch"), ButtonBar.ButtonData.CANCEL_CLOSE);
            if (Dialogs.ask(window, Alert.AlertType.CONFIRMATION, Texts.get("missingMedia.title"),
                    Texts.get("missingMedia.searchHeader"),
                    message(Texts.count("missingMedia.searchText", others.size(), chosen.getParent())), search, skip)
                    == search) {
                searchMissing(window, chosen.getParentFile().toPath());
            }
        }
    }

    /** Looks for all missing media in a folder and its subfolders, uses what it finds and says how much. */
    private void searchMissing(Window window, Path folder) {
        List<MediaItem> wanted = missingMedia();
        if (wanted.isEmpty()) {
            return;
        }
        Map<MediaItem, MediaItem> restored;
        try {
            restored = ProgressDialog.run(window, Texts.get("missingMedia.title"),
                    Texts.get("missingMedia.searching", folder), progress -> {
                        Map<String, Path> found = MediaSearch.search(folder, wanted, progress::cancelled);
                        return progress.cancelled() ? null : restore(wanted, found);
                    });
        } catch (Exception e) {
            Log.warn("media", "Searching for missing media failed", e);
            Dialogs.error(window, e, "missingMedia.title", "missingMedia.failed");
            return;
        }
        if (restored == null) {
            Log.info("media", "Search for missing media cancelled");
            return;
        }
        apply(restored);
        Log.info("media", "Search for missing media: found " + restored.size() + " of " + wanted.size());
        int stillMissing = wanted.size() - restored.size();
        Dialogs.ask(window, Alert.AlertType.INFORMATION, Texts.get("missingMedia.title"),
                restored.isEmpty() ? Texts.get("missingMedia.noneFound")
                        : Texts.get("missingMedia.found", restored.size(), wanted.size()),
                restored.isEmpty() ? Texts.get("missingMedia.noneFoundText")
                        : stillMissing == 0 ? Texts.get("missingMedia.allFound")
                        : Texts.count("missingMedia.stillMissing", stillMissing), ButtonType.OK);
    }

    /** A message text that wraps at word boundaries, wide enough for a path on its own line. */
    private static Label message(String text) {
        Label label = new Label(text);
        label.setWrapText(true);
        label.setPrefWidth(MESSAGE_WIDTH);
        return label;
    }

    /**
     * Gives the media the files found (in the background: may copy large videos). A file another medium already
     * uses is left out.
     *
     * @return the media restored, old → new
     */
    private Map<MediaItem, MediaItem> restore(List<MediaItem> items, Map<String, Path> found) throws IOException {
        Map<MediaItem, MediaItem> restored = new LinkedHashMap<>();
        for (MediaItem item : items) {
            Path path = found.get(item.file());
            if (path != null) {
                MediaItem now = file.restoreMedia(item, path);
                if (now.file().equals(item.file()) || tree.getChronicleData().getMediaItem(now.file()) == null) {
                    restored.put(item, now);
                }
            }
        }
        return restored;
    }

    /** Stores what changed about the restored media as one undo step and shows them again. */
    private void apply(Map<MediaItem, MediaItem> restored) {
        if (restored.isEmpty()) {
            return;
        }
        Map<MediaItem, MediaItem> changed = new LinkedHashMap<>();
        restored.forEach((old, now) -> {
            cache.forget(old.file());
            if (!now.equals(old)) {
                changed.put(old, now);
            }
        });
        if (!changed.isEmpty()) {
            tree.editMedia(EditDescription.Media.relinked(changed.size()),
                    d -> changed.forEach((old, now) -> d.moveMediaItem(old.file(), now)));
        }
        Set<String> stillMissing = new HashSet<>(missing);
        restored.keySet().forEach(i -> stillMissing.remove(i.file()));
        missing = Set.copyOf(stillMissing);
        onChanged.run();
    }

    // --- Editing persons -----------------------------------------------------

    /**
     * Copies the files into the chronicle and links them to the person (without a spot yet).
     * This does not add the media yet (that happens together with the person edit, see
     * {@link FamilyTree#updatePerson}).
     *
     * @return the new media, and those of the chronicle with the same content as a file; add them with
     *         {@link ChronicleData#addOrLink}. Files that could not be copied are left out (they were shown to the user)
     */
    public List<MediaItem> importFor(Person person, List<File> files) {
        return importFiles(owner, files, false).stream()
                .map(i -> linked(i, MediaTag.withoutPosition(person.getId())))
                .toList();
    }

    // --- Internal ------------------------------------------------------------------------

    /** @return person to jump to, or {@code null} */
    private Person addMedia(Window window) {
        return addMedia(window, null);
    }

    /**
     * Lets the user choose files, adds them in one undo step and opens the first one.
     *
     * @param tag tag every new medium gets, or {@code null}
     * @return person to jump to, or {@code null}
     */
    private Person addMedia(Window window, MediaTag tag) {
        return addFiles(window, ChronicleFileChooser.showMediaDialog(window), tag);
    }

    /** {@link #addMedia(Window, MediaTag)} after the files are chosen; also opens those that were already here. */
    Person addFiles(Window window, List<File> files, MediaTag tag) {
        List<MediaItem> imported = importFiles(window, files, false).stream()
                .map(i -> tag == null ? i : linked(i, tag)).toList();
        if (imported.isEmpty()) {
            return null;
        }
        int added = (int) imported.stream()
                .filter(i -> tree.getChronicleData().getMediaItem(i.file()) == null).count();
        EditDescription.Media description = added > 0 || tag == null ? EditDescription.Media.added(added)
                : EditDescription.Media.ofPerson(MediaChange.LINK, tag.personId(), tree.getPerson(tag.personId()),
                        imported.get(0).type());
        tree.editMedia(description, d -> imported.forEach(d::addOrLink));
        onChanged.run();
        return openAll(window, imported, tag == null ? null : tag.personId());
    }

    /** The medium with the tag, unless the person already has one (perhaps with a spot). */
    private static MediaItem linked(MediaItem item, MediaTag tag) {
        return item.shows(tag.personId()) ? item : item.withTag(tag);
    }

    /**
     * Opens all of the media: first the images and, when that window is closed, audio and video in theirs. Jumping to
     * a person leaves out the second window.
     *
     * @param firstId ID of the person the media were added to, or {@code null}
     * @return person to jump to, or {@code null}
     */
    private Person openAll(Window window, List<MediaItem> media, String firstId) {
        for (boolean images : new boolean[] {true, false}) {
            List<MediaItem> group = media.stream().filter(m -> m.isImage() == images).toList();
            Person target = group.isEmpty() ? null : openMedia(window, group, 0, firstId);
            if (target != null) {
                return target;
            }
        }
        return null;
    }

    private Person openMedia(Window window, List<MediaItem> media, int index) {
        return openMedia(window, media, index, null);
    }

    /**
     * Opens a medium and waits until the window is closed: images in the image window
     * (viewing and tagging), audio and video in the player window. Paging goes through the
     * media of the same group (images or audio/video) from the list.
     *
     * @param firstId ID of the person at the top of the choice list when tagging, or {@code null}
     * @return person to jump to, or {@code null}
     */
    private Person openMedia(Window window, List<MediaItem> media, int index, String firstId) {
        Supplier<List<Person>> choices = () -> withFirst(persons.get(), firstId);
        MediaItem chosen = media.get(index);
        List<MediaItem> group = media.stream().filter(m -> m.isImage() == chosen.isImage()).toList();
        int start = group.indexOf(chosen);
        if (chosen.isImage()) {
            return new ImageTagWindow(window, tree, cache, group, start, choices, onChanged, this::choosePortrait)
                    .showAndWait();
        }
        return new MediaPlayerWindow(window, tree, file, group, start, choices, onChanged).showAndWait();
    }

    /** The persons in their order, but the one with this ID (if there is one) at the top. */
    static List<Person> withFirst(List<Person> persons, String firstId) {
        return persons.stream().sorted(Comparator.comparing(p -> !p.getId().equals(firstId))).toList();
    }

    /**
     * Copies the files into the chronicle. Files that fail are skipped and reported together in one message. A file
     * whose content is already in the chronicle is not copied again: the medium here is used instead, and a message
     * says so (not for portraits, where it makes no difference).
     *
     * @param imagesOnly allow images only (e.g. for portraits)
     * @return the new media (without tags) and the media already here, each once
     */
    private List<MediaItem> importFiles(Window window, List<File> files, boolean imagesOnly) {
        List<MediaItem> imported = new ArrayList<>();
        Map<File, MediaItem> known = new LinkedHashMap<>();
        Map<File, IOException> failed = new LinkedHashMap<>();
        for (File f : files) {
            try {
                MediaItem same = file.findSame(f.toPath(), imported).orElse(null);
                if (same != null && useKnown(same, f)) {
                    known.put(f, same);
                    continue;
                }
                MediaStorage storage = tree.getMediaStorage();
                MediaItem media = imagesOnly ? file.importImage(f.toPath(), storage)
                        : file.importMedia(f.toPath(), storage);
                imported.add(media);
                // only the extension, never the file name or path: they may be personal
                Log.info("media", "Added " + media.type() + " " + MediaType.extension(f.getName()) + " ("
                        + f.length() / 1024 + " KB), " + storage);
            } catch (IOException e) {
                Log.warn("media", "Could not add a " + MediaType.extension(f.getName()) + " file", e);
                failed.put(f, e);
            }
        }
        if (!failed.isEmpty()) {
            showImportFailures(window, failed, imported.size());
        }
        if (!known.isEmpty()) {
            Log.info("media", known.size() + " files were already in the chronicle");
            if (!imagesOnly) {
                showKnown(window, known);
            }
        }
        return Stream.concat(imported.stream(), known.values().stream()).distinct().toList();
    }

    /**
     * Whether a medium already here can stand in for the file. If its own file in the media folder is missing, it gets
     * this one; a missing file that was left where it was cannot be replaced here, so the file is added as a new one.
     */
    private boolean useKnown(MediaItem same, File source) throws IOException {
        if (!file.isMissing(same)) {
            return true;
        }
        if (MediaFiles.isAbsolute(same.file())) {
            return false;
        }
        file.restoreMedia(same, source.toPath());
        cache.forget(same.file());
        missing = missing.stream().filter(key -> !key.equals(same.file())).collect(Collectors.toSet());
        Log.info("media", "Missing " + same.type() + " found again when adding it");
        return true;
    }

    /** Says which of the chosen files were not added because they are already here. */
    private static void showKnown(Window window, Map<File, MediaItem> known) {
        String names = known.entrySet().stream().limit(MAX_KNOWN_SHOWN)
                .map(e -> "• " + Texts.get("media.alreadyHereAs", e.getKey().getName(), MediaTiles.title(e.getValue())))
                .collect(Collectors.joining("\n"));
        Dialogs.ask(window, Alert.AlertType.INFORMATION, Texts.get("media.addTitle"),
                Texts.count("media.alreadyHere", known.size()),
                names + (known.size() > MAX_KNOWN_SHOWN ? "\n…" : "") + "\n\n" + Texts.get("media.alreadyHereText"),
                ButtonType.OK);
    }

    /** One message for all files that could not be added (instead of one window per file). */
    private static void showImportFailures(Window window, Map<File, IOException> failed, int added) {
        boolean onlyFormats = failed.values().stream().allMatch(e -> e instanceof ProblemException p
                && (p.problem() == Problem.UNSUPPORTED_MEDIA || p.problem() == Problem.UNSUPPORTED_IMAGE));
        StringBuilder text = new StringBuilder();
        if (onlyFormats) {
            text.append(failed.keySet().stream().map(File::getName).collect(Collectors.joining(", ")))
                    .append("\n\n").append(Texts.get("media.unsupportedFormats"));
        } else {
            failed.forEach((f, e) -> text.append("• ").append(f.getName()).append(": ").append(ErrorText.of(e))
                    .append('\n'));
        }
        if (added > 0) {
            text.append('\n').append(Texts.count("media.othersAdded", added));
        }
        Dialogs.failure(window, failed.values().iterator().next(), "media.addTitle",
                Texts.count("media.addFailed", failed.size()), text.toString().strip(), ButtonType.OK);
    }

    private void jump(Person person) {
        if (person != null) {
            jumpTo.accept(person);
        }
    }
}
