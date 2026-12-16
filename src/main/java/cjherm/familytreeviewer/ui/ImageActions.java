package cjherm.familytreeviewer.ui;

import cjherm.familytreeviewer.log.Log;
import cjherm.familytreeviewer.model.ChronikData;
import cjherm.familytreeviewer.model.ChronikDocument;
import cjherm.familytreeviewer.model.ChronikImage;
import cjherm.familytreeviewer.model.FamilyTree;
import cjherm.familytreeviewer.model.ImageTag;
import cjherm.familytreeviewer.model.Person;
import cjherm.familytreeviewer.model.Portrait;
import cjherm.familytreeviewer.texts.Texts;
import javafx.scene.Cursor;
import javafx.scene.Node;
import javafx.scene.control.ContextMenu;
import javafx.scene.control.MenuItem;
import javafx.scene.control.Tooltip;
import javafx.scene.image.Image;
import javafx.scene.input.MouseButton;
import javafx.stage.Window;

import java.io.File;
import java.io.IOException;
import java.util.ArrayList;
import java.util.List;
import java.util.Optional;
import java.util.function.Consumer;
import java.util.function.Supplier;

/**
 * Media of an open file (images, audio, video): add, view or play, tag or link persons,
 * overview of all media, set portraits (from images only). Also provides thumbnails and the
 * portrait for the person view.
 */
final class ImageActions implements PersonView.ImageSupport {

    /** Default crop around a tagged spot (usually a face), relative to the largest possible height. */
    private static final double TAGGED_PORTRAIT_SIZE = 0.35;
    /** Default crop without a tagged spot: a large part of the image centre. */
    private static final double UNTAGGED_PORTRAIT_SIZE = 0.8;

    private final Window owner;
    private final ChronikDocument file;
    private final FamilyTree tree;
    private final ImageCache cache;
    private final Supplier<List<Person>> persons;
    private final Runnable onChanged;
    private final Consumer<Person> jumpTo;

    /**
     * @param persons   persons for the choice list when tagging (sorted)
     * @param onChanged called after every change to images
     * @param jumpTo    jumps to a person (e.g. "Zu … springen" in the image window)
     */
    ImageActions(Window owner, ChronikDocument file, Supplier<List<Person>> persons,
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
    public List<ChronikImage> imagesOf(Person person) {
        return tree.getChronikData().getImagesOf(person.getId());
    }

    @Override
    public Image thumbnail(ChronikImage image, double height) {
        return cache.thumbnail(image, height);
    }

    @Override
    public void open(List<ChronikImage> images, int index) {
        jump(openMedia(owner, images, index));
    }

    // --- Portrait -----------------------------------------------------------------------

    @Override
    public Node portrait(Person person, double height) {
        ChronikData data = tree.getChronikData();
        Portrait portrait = data.getPortrait(person.getId());
        ChronikImage image = portrait == null ? null : data.getImage(portrait.file());
        PortraitView view = new PortraitView(image == null ? null : cache.portraitSource(image), portrait, height);
        if (image == null) {
            Tooltip.install(view, new Tooltip(Texts.get("portrait.noneTooltip")));
            return view;
        }
        view.setCursor(Cursor.HAND);
        Tooltip.install(view, new Tooltip(Texts.get("portrait.tooltip")));
        view.setOnMouseClicked(e -> {
            if (e.getButton() == MouseButton.PRIMARY) {
                List<ChronikImage> images = imagesOf(person);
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
    Node plainPortrait(Person person, double height) {
        ChronikData data = tree.getChronikData();
        Portrait portrait = data.getPortrait(person.getId());
        ChronikImage image = portrait == null ? null : data.getImage(portrait.file());
        return new PortraitView(image == null ? null : cache.portraitSource(image), portrait, height);
    }

    @Override
    public void usePortrait(Person person, ChronikImage image) {
        choosePortrait(owner, person.getId(), image);
    }

    /**
     * Opens the crop dialog and sets the result as the portrait right away (own undo step;
     * the person is linked to the image if needed).
     */
    private void choosePortrait(Window window, String personId, ChronikImage image) {
        String name = PersonFormat.name(tree, personId);
        cropPortrait(window, personId, image, tree.getChronikData().getPortrait(personId)).ifPresent(portrait -> {
            if (tree.editImages(Texts.get("undo.setPortrait", name), d -> d.setPortrait(portrait))) {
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
    private Optional<Portrait> cropPortrait(Window window, String personId, ChronikImage image, Portrait existing) {
        Image full = cache.full(image);
        if (full.isError() || full.getWidth() <= 0) {
            Exception cause = full.getException() != null ? full.getException()
                    : new IOException(Texts.get("portrait.loadFailed"));
            Dialogs.error(window, Texts.get("portrait.title"), Texts.get("portrait.loadFailed"), cause);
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
    PersonEditDialog.PortraitSupport portraitSupport(Person person) {
        String personId = person.getId();
        return new PersonEditDialog.PortraitSupport() {
            @Override
            public Node preview(PersonEditDialog.PortraitChange change, double height) {
                Portrait portrait = change == null ? tree.getChronikData().getPortrait(personId) : change.portrait();
                ChronikImage source = portrait == null ? null : sourceOf(portrait, change);
                return new PortraitView(source == null ? null : cache.portraitSource(source), portrait, height);
            }

            @Override
            public Optional<PersonEditDialog.PortraitChange> choose(Window window,
                                                                     PersonEditDialog.PortraitChange current) {
                return choosePortraitForEdit(window, person, current);
            }
        };
    }

    /**
     * Change to the images that applies a portrait chosen in the edit dialog
     * (for {@link FamilyTree#updatePerson}).
     */
    static Consumer<ChronikData> portraitEdit(Person person, PersonEditDialog.PortraitChange change) {
        return d -> {
            if (change.newImage() != null) {
                d.addImage(change.newImage());
            }
            if (change.portrait() == null) {
                d.removePortrait(person.getId());
            } else {
                d.setPortrait(change.portrait());
            }
        };
    }

    private Optional<PersonEditDialog.PortraitChange> choosePortraitForEdit(
            Window window, Person person, PersonEditDialog.PortraitChange current) {
        String personId = person.getId();
        ChronikData data = tree.getChronikData();
        Portrait shown = current == null ? data.getPortrait(personId) : current.portrait();

        List<ChronikImage> own = imagesOf(person).stream().filter(ChronikImage::isImage).toList();
        List<ChronikImage> others = data.getImages().stream()
                .filter(i -> i.isImage() && !i.shows(personId)).toList();
        PortraitSourceDialog.Choice choice = new PortraitSourceDialog(window, person.getFullName(), own, others,
                shown == null ? null : shown.file(), i -> cache.thumbnail(i, 90)).showAndWait().orElse(null);

        if (choice instanceof PortraitSourceDialog.Remove) {
            return Optional.of(new PersonEditDialog.PortraitChange(null, null));
        }
        if (choice instanceof PortraitSourceDialog.Existing existing) {
            return cropPortrait(window, personId, existing.image(), shown)
                    .map(p -> new PersonEditDialog.PortraitChange(p, null));
        }
        if (choice instanceof PortraitSourceDialog.FromDisk) {
            File source = ChronikFileChooser.showImageDialog(window, Texts.get("portrait.choosePhoto"));
            List<ChronikImage> imported = source == null ? null : importFiles(List.of(source), true);
            if (imported == null) {
                return Optional.empty();
            }
            ChronikImage image = imported.get(0);
            return cropPortrait(window, personId, image, null)
                    .map(p -> new PersonEditDialog.PortraitChange(p, image));
        }
        return Optional.empty();
    }

    /** Image the portrait comes from: a newly chosen photo or an image of the chronik. */
    private ChronikImage sourceOf(Portrait portrait, PersonEditDialog.PortraitChange change) {
        if (change != null && change.newImage() != null && change.newImage().file().equals(portrait.file())) {
            return change.newImage();
        }
        return tree.getChronikData().getImage(portrait.file());
    }

    private void removePortrait(String personId) {
        String name = PersonFormat.name(tree, personId);
        if (tree.editImages(Texts.get("undo.removePortrait", name), d -> d.removePortrait(personId))) {
            onChanged.run();
        }
    }

    // --- Menu ------------------------------------------------------------------------

    /** "Medien hinzufügen": adds media without a person and opens them for tagging. */
    void addImages() {
        jump(addImages(owner));
    }

    /** "Alle Medien": overview of all media of the chronik (for the right page of the main window). */
    GalleryView galleryView(Consumer<Person> jumpTo) {
        return new GalleryView(tree, cache, this::openMedia, this::addImages, jumpTo);
    }

    // --- Editing persons -----------------------------------------------------

    /**
     * Copies the files into the chronik and links them to the person (without a spot yet).
     * This does not add the media yet (that happens together with the person edit, see
     * {@link FamilyTree#updatePerson}).
     *
     * @return the new media, or {@code null} on an error
     */
    List<ChronikImage> importFor(Person person, List<File> files) {
        List<ChronikImage> imported = importFiles(files, false);
        return imported == null ? null : imported.stream()
                .map(i -> i.withTag(ImageTag.withoutPosition(person.getId())))
                .toList();
    }

    // --- Internal ------------------------------------------------------------------------

    /** @return person to jump to, or {@code null} */
    private Person addImages(Window window) {
        List<ChronikImage> imported = importFiles(ChronikFileChooser.showMediaDialog(window), false);
        if (imported == null || imported.isEmpty()) {
            return null;
        }
        String description = Texts.count("undo.addMedia", imported.size());
        tree.editImages(description, d -> imported.forEach(d::addImage));
        onChanged.run();
        return openMedia(window, imported, 0);
    }

    /**
     * Opens a medium and waits until the window is closed: images in the image window
     * (viewing and tagging), audio and video in the player window. Paging goes through the
     * media of the same group (images or audio/video) from the list.
     *
     * @return person to jump to, or {@code null}
     */
    private Person openMedia(Window window, List<ChronikImage> media, int index) {
        ChronikImage chosen = media.get(index);
        List<ChronikImage> group = media.stream().filter(m -> m.isImage() == chosen.isImage()).toList();
        int start = group.indexOf(chosen);
        if (chosen.isImage()) {
            return new ImageTagWindow(window, tree, cache, group, start, persons, onChanged, this::choosePortrait)
                    .showAndWait();
        }
        return new MediaPlayerWindow(window, tree, file, group, start, persons, onChanged).showAndWait();
    }

    /**
     * @param imagesOnly allow images only (e.g. for portraits)
     * @return the new media (without tags), or {@code null} on an error
     */
    private static String extension(File f) {
        String name = f.getName();
        int dot = name.lastIndexOf('.');
        return dot < 0 ? "(no extension)" : name.substring(dot).toLowerCase(java.util.Locale.ROOT);
    }

    private List<ChronikImage> importFiles(List<File> files, boolean imagesOnly) {
        List<ChronikImage> imported = new ArrayList<>();
        for (File f : files) {
            try {
                ChronikImage media = imagesOnly ? file.importImage(f.toPath()) : file.importMedia(f.toPath());
                imported.add(media);
                Log.info("media", "Added " + media.type() + " " + extension(f) + " (" + f.length() / 1024 + " KB) as "
                        + media.file());
            } catch (IOException e) {
                Dialogs.error(owner, Texts.get("media.addFailed"), f.getAbsolutePath(), e);
                return null;
            }
        }
        return imported;
    }

    private void jump(Person person) {
        if (person != null) {
            jumpTo.accept(person);
        }
    }
}
