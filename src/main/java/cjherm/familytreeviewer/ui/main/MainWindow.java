package cjherm.familytreeviewer.ui.main;

import cjherm.familytreeviewer.app.AppSettings;
import cjherm.familytreeviewer.chronicle.ChronicleDocument;
import cjherm.familytreeviewer.log.Log;
import cjherm.familytreeviewer.model.ChronicleData;
import cjherm.familytreeviewer.model.Conflict;
import cjherm.familytreeviewer.model.FamilyTree;
import cjherm.familytreeviewer.model.MediaItem;
import cjherm.familytreeviewer.model.Person;
import cjherm.familytreeviewer.model.PersonData;
import cjherm.familytreeviewer.net.Http;
import cjherm.familytreeviewer.texts.Texts;
import cjherm.familytreeviewer.ui.calendar.CalendarView;
import cjherm.familytreeviewer.ui.common.Dialogs;
import cjherm.familytreeviewer.ui.common.Shortcuts;
import cjherm.familytreeviewer.ui.common.Styles;
import cjherm.familytreeviewer.ui.common.Toast;
import cjherm.familytreeviewer.ui.export.GedcomExportDialog;
import cjherm.familytreeviewer.ui.format.EditText;
import cjherm.familytreeviewer.ui.map.MapPane;
import cjherm.familytreeviewer.ui.media.GalleryView;
import cjherm.familytreeviewer.ui.media.MediaActions;
import cjherm.familytreeviewer.ui.person.ConflictDialog;
import cjherm.familytreeviewer.ui.person.PersonEditDialog;
import cjherm.familytreeviewer.ui.person.PersonListPane;
import cjherm.familytreeviewer.ui.person.PersonSearchField;
import cjherm.familytreeviewer.ui.person.PersonView;
import cjherm.familytreeviewer.ui.settings.SettingsDialog;
import cjherm.familytreeviewer.ui.tree.FamilyTreeView;
import cjherm.familytreeviewer.ui.update.UpdateFlow;
import cjherm.familytreeviewer.update.Updater;
import javafx.application.Platform;
import javafx.scene.shape.SVGPath;
import javafx.scene.layout.Priority;
import javafx.scene.layout.HBox;
import javafx.scene.control.Tooltip;
import javafx.scene.control.Button;
import javafx.geometry.Pos;
import javafx.geometry.Insets;
import javafx.geometry.Rectangle2D;
import javafx.scene.Group;
import javafx.scene.Node;
import javafx.scene.Scene;
import javafx.scene.control.MenuButton;
import javafx.scene.control.MenuItem;
import javafx.scene.control.SeparatorMenuItem;
import javafx.scene.control.ToggleButton;
import javafx.scene.control.ToggleGroup;
import javafx.scene.input.KeyCode;
import javafx.scene.input.KeyCombination;
import javafx.scene.input.MouseEvent;
import javafx.scene.layout.BorderPane;
import javafx.scene.layout.StackPane;
import javafx.scene.layout.VBox;
import javafx.stage.Screen;
import javafx.stage.Stage;

import java.io.File;
import java.io.IOException;
import java.util.EnumMap;
import java.util.EnumSet;
import java.util.List;
import java.util.Map;
import java.util.Objects;
import java.util.Optional;
import java.util.Set;
import java.util.concurrent.ThreadLocalRandom;
import java.util.function.BiPredicate;
import java.util.function.Consumer;

/**
 * Main window: on top "Chronicle" (menu), the person search, undo and redo, below two pages in A4 portrait format
 * ({@link PagesPane}) whose content is chosen by the bookmarks (initially the family tree around the
 * selected person on the left, their details on the right). On opening, the person last selected in
 * the chronicle is shown, otherwise a random one.
 * <p>
 * Changes go straight into the working copy of the file; "Save" transfers them into the
 * original (see {@link DocumentSaver}). Before closing and before opening another file, the user
 * is asked about unsaved changes.
 */
public class MainWindow {

    /** Minimum size of the window content (without border and title bar), as the user wished. */
    private static final double MIN_CONTENT_WIDTH = 1280;
    private static final double MIN_CONTENT_HEIGHT = 960;

    private final Stage stage;
    private final ChronicleDocument file;
    private final FamilyTree tree;
    private final BiPredicate<File, Stage> onOpenFile;
    private final DocumentSaver saver;
    private final MediaActions images;

    private final PersonListPane personList;
    private final PersonView personView;
    private final FamilyTreeView treeView;

    /**
     * What a page shows; chosen via the bookmarks on its outer edge, in this order from top
     * to bottom (user's wish).
     */
    private enum Page {
        PERSON("page.person"), LIST("page.list"), MEDIA("page.media"), TREE("page.tree"), CALENDAR("page.calendar"),
        MAP("page.map");

        private final String title;

        Page(String key) {
            this.title = Texts.get(key);
        }
    }

    /** One of the two book pages with its bookmarks. */
    private static final class Side {
        private final StackPane holder = new StackPane();
        private final Map<Page, ToggleButton> bookmarks = new EnumMap<>(Page.class);
        private final boolean left;
        private Page page;

        Side(boolean left, Page page) {
            this.left = left;
            this.page = page;
        }
    }

    private final Side leftSide = new Side(true, Page.TREE);
    private final Side rightSide = new Side(false, Page.PERSON);
    // only created when first opened (the map only loads something from the internet then)
    private MapPane mapPane;
    private CalendarView calendarView;
    private GalleryView galleryView;
    /** Person list of the "List" page (own instance besides the one in the person view). */
    private PersonListPane listPage;
    private boolean syncingListPage;

    private MenuItem saveItem;
    private final Button undoButton = historyButton(UNDO_ICON);
    private final Button redoButton = historyButton(REDO_ICON);

    /**
     * @param onOpenFile opens another file (second argument: this window as owner for error
     *                   messages); returns {@code true} on success, then this window closes
     */
    public MainWindow(Stage stage, ChronicleDocument file, BiPredicate<File, Stage> onOpenFile) {
        this.stage = stage;
        this.file = file;
        this.tree = file.getTree();
        this.onOpenFile = onOpenFile;
        this.saver = new DocumentSaver(stage, file, this::updateTitle);

        this.personList = new PersonListPane(tree);
        this.images = new MediaActions(stage, file, personList::getPersons, this::afterMediaChange,
                personList::select);
        this.personView = new PersonView(personList::select, this::edit, images);
        personView.setOnShowPlace((what, event) -> {
            if (!mapAvailable()) {
                return;
            }
            // open the map on the other page if possible, so the person stays visible
            if (sideShowing(Page.MAP) == null) {
                showPage(leftSide.page == Page.PERSON ? rightSide : leftSide, Page.MAP);
            }
            mapPane.showPlace(personList.getSelected(), what, event);
        });
        this.treeView = new FamilyTreeView(tree, images, personList::select, true);
        personList.setOnSelect(this::showPerson);
    }

    public void show() {
        tree.setMaxUndoSteps(AppSettings.getMaxUndoSteps());
        leftSide.holder.getChildren().setAll(treeView);
        rightSide.holder.getChildren().setAll(personView);
        undoButton.setOnAction(e -> undo());
        redoButton.setOnAction(e -> redo());
        MenuButton chronicle = createChronicleMenu();
        PersonSearchField search = new PersonSearchField(personList::getPersons, personList::select);
        HBox toolbar = new HBox(6, chronicle, search.withIcon(), undoButton, redoButton);
        toolbar.setAlignment(Pos.CENTER);
        toolbar.setPadding(new Insets(8, 0, 0, 0));
        Styles.style(toolbar, "pages"); // same background as the "table" under the pages
        PagesPane pages = new PagesPane(leftSide.holder, rightSide.holder,
                createBookmarks(leftSide), createBookmarks(rightSide));
        updateMapBookmarks();
        VBox.setVgrow(pages, Priority.ALWAYS);
        BorderPane root = new BorderPane(new VBox(toolbar, pages));
        updateTitle();
        // pages as high as the screen allows (leave room for the title bar and the toolbar)
        Rectangle2D screen = Screen.getPrimary().getVisualBounds();
        double[] size = PagesPane.sizeForPageHeight(screen.getHeight() * 0.9 - 100);
        double width = Math.max(MIN_CONTENT_WIDTH, Math.min(size[0], screen.getWidth() * 0.95));
        double height = Math.max(MIN_CONTENT_HEIGHT, size[1] + 45); // + toolbar
        Scene scene = new Scene(root, width, height);
        // shortcuts: a menu button does not register those of its items itself (unlike a menu bar)
        for (MenuItem item : chronicle.getItems()) {
            if (item.getAccelerator() != null) {
                scene.getAccelerators().put(item.getAccelerator(), () -> {
                    if (!item.isDisable()) {
                        item.fire();
                    }
                });
            }
        }
        scene.getAccelerators().put(Shortcuts.of(KeyCode.Z), this::undo);
        scene.getAccelerators().put(Shortcuts.of(KeyCode.Y), this::redo);
        stage.setScene(scene);
        stage.setOnCloseRequest(e -> {
            if (!saver.confirmUnsavedChanges()) {
                e.consume();
            }
        });
        stage.setOnHidden(e -> file.close());
        stage.show();
        // do not preselect the search field (JavaFX otherwise focuses the first input field), so its
        // prompt text "Person suchen…" is visible
        root.requestFocus();
        // minimum content size: 1280 × 960, and the pages not smaller than PagesPane.MIN_PAGE_WIDTH
        stage.setMinWidth(stage.getWidth() - stage.getScene().getWidth()
                + Math.max(MIN_CONTENT_WIDTH, root.minWidth(-1)));
        stage.setMinHeight(stage.getHeight() - stage.getScene().getHeight()
                + Math.max(MIN_CONTENT_HEIGHT, root.minHeight(-1)));
        personList.select(startPerson());
        Log.info("ui", "Main window shown, " + (int) stage.getWidth() + "x" + (int) stage.getHeight());
        UpdateFlow.checkAutomatically(stage, this::installUpdate);
    }

    /** The person last selected in this chronicle, otherwise a random one (or {@code null}). */
    private Person startPerson() {
        String last = AppSettings.getLastPerson(file.getFile());
        Person person = last == null ? null : tree.getPerson(last);
        if (person != null || tree.getPersons().isEmpty()) {
            return person;
        }
        List<Person> all = List.copyOf(tree.getPersons());
        return all.get(ThreadLocalRandom.current().nextInt(all.size()));
    }

    /** Shows the person (person view, centre of the family tree, map, list). */
    private void showPerson(Person person) {
        Log.debug("ui", "Person shown: " + (person == null ? "-" : person.getId()));
        personView.show(person);
        treeView.show(person);
        if (sideShowing(Page.MAP) != null) {
            mapPane.update(person);
        }
        syncListPage(person);
        if (person != null) {
            AppSettings.setLastPerson(file.getFile(), person.getId());
        }
    }

    // --- Menu ----------------------------------------------------------------------

    /** "Chronicle" button left of undo/redo, with the commands of the former menu bar. */
    private MenuButton createChronicleMenu() {
        MenuItem newItem = item(Texts.get("menu.new"), Shortcuts.of(KeyCode.N), () -> { });
        newItem.setDisable(true); // not implemented yet
        saveItem = item(Texts.get("save.save"), Shortcuts.of(KeyCode.S), saver::save);

        MenuButton chronicle = new MenuButton(Texts.get("menu.chronik"));
        chronicle.setFocusTraversable(false);
        chronicle.getItems().addAll(
                newItem,
                item(Texts.get("menu.open"), Shortcuts.of(KeyCode.O), this::openFile),
                saveItem,
                item(Texts.get("menu.saveAs"), Shortcuts.withShift(KeyCode.S), saver::saveAs),
                item(Texts.get("export.button"), Shortcuts.of(KeyCode.E), () -> GedcomExportDialog.show(stage, file)),
                new SeparatorMenuItem(),
                item(Texts.get("media.add"), null, images::addMedia),
                new SeparatorMenuItem(),
                item(Texts.get("menu.settings"), null, this::openSettings),
                new SeparatorMenuItem(),
                item(Texts.get("start.exit"), null, this::exit));

        return chronicle;
    }

    private static MenuItem item(String text, KeyCombination accelerator, Runnable action) {
        MenuItem item = new MenuItem(text);
        item.setAccelerator(accelerator);
        item.setOnAction(e -> {
            Log.info("ui", "Menu: " + text);
            action.run();
        });
        return item;
    }

    private void openFile() {
        File selected = ChronicleFileChooser.showOpenDialog(stage);
        if (selected == null || !saver.confirmUnsavedChanges()) {
            return;
        }
        if (selected.toPath().toAbsolutePath().normalize().equals(file.getFile())) {
            // reloading the same file: close it first, otherwise it still counts as open
            stage.hide();
            onOpenFile.test(selected, null);
        } else if (onOpenFile.test(selected, stage)) {
            stage.close();
        }
    }

    /** Starts the update (after asking about unsaved changes) and exits; it restarts the program. */
    private void installUpdate(Updater.Staged staged) {
        if (!saver.confirmUnsavedChanges()) {
            return; // downloaded again next time
        }
        Log.info("update", "Installing version " + staged.version() + "; the program exits");
        try {
            Updater.install(staged);
        } catch (IOException e) {
            Dialogs.error(stage, Texts.get("update.title"), Texts.get("update.installFailedHeader"), e);
            return;
        }
        file.close();
        Platform.exit();
    }

    private void exit() {
        if (saver.confirmUnsavedChanges()) {
            file.close();
            Platform.exit();
        }
    }

    private void openSettings() {
        SettingsDialog dialog = new SettingsDialog(stage, tree.countNameDays());
        boolean saved = dialog.showAndWait().orElse(false);
        if (dialog.stagedUpdate() != null) {
            installUpdate(dialog.stagedUpdate());
            return;
        }
        if (saved) {
            tree.setMaxUndoSteps(AppSettings.getMaxUndoSteps());
            if (!AppSettings.isNameDaysEnabled() && tree.removeNameDays()) {
                afterChange(null);
            } else {
                personView.refresh();
                refreshSideWindows();
            }
            updateTitle();
            updateMapBookmarks();
        }
    }

    // --- Book pages: person, list, media, family tree, calendar, map ------------

    /**
     * Bookmarks like in a book, rotated by 90° on the outer edge of the page: on the right the
     * text runs top to bottom, on the left bottom to top.
     */
    private Node createBookmarks(Side side) {
        ToggleGroup group = new ToggleGroup();
        VBox box = new VBox(4);
        for (Page p : Page.values()) {
            ToggleButton button = new ToggleButton(p.title);
            button.setToggleGroup(group);
            button.setFocusTraversable(false);
            button.setRotate(side.left ? -90 : 90); // the rounded edge points outwards
            Styles.style(button, "bookmark");
            // the selected bookmark stays selected (no "deselecting" by click)
            button.addEventFilter(MouseEvent.MOUSE_PRESSED, e -> {
                if (button.isSelected()) {
                    e.consume();
                }
            });
            if (p == Page.MAP) {
                // switched off: greyed out (CSS class "unavailable"), a click only explains why
                button.addEventFilter(MouseEvent.MOUSE_PRESSED, e -> {
                    if (!mapAvailable()) {
                        e.consume();
                    }
                });
            }
            button.setOnAction(e -> showPage(side, p));
            side.bookmarks.put(p, button);
            box.getChildren().add(new Group(button)); // Group: the rotation counts for the layout
        }
        side.bookmarks.get(side.page).setSelected(true);
        return box;
    }

    /**
     * Whether the map may be shown (online functions and the map allowed in the settings); if not,
     * a toast says where to switch it on.
     */
    private boolean mapAvailable() {
        if (Http.Feature.MAP_TILES.allowed()) {
            return true;
        }
        Log.info("ui", "Map requested while switched off: message shown");
        Toast.show(stage, AppSettings.isOnlineAllowed() ? Texts.get("map.disabledToast") : Texts.get("online.disabledToast"));
        return false;
    }

    /**
     * Greys out the "Map" bookmarks while the map is switched off; a page showing the map then
     * shows another content.
     */
    private void updateMapBookmarks() {
        boolean available = Http.Feature.MAP_TILES.allowed();
        for (Side side : List.of(leftSide, rightSide)) {
            ToggleButton bookmark = side.bookmarks.get(Page.MAP);
            bookmark.getStyleClass().remove("unavailable");
            if (!available) {
                bookmark.getStyleClass().add("unavailable");
            }
        }
        Side showing = sideShowing(Page.MAP);
        if (!available && showing != null) {
            Side other = showing == leftSide ? rightSide : leftSide;
            showPage(showing, other.page == Page.PERSON ? Page.TREE : Page.PERSON);
        }
    }

    /** The page currently showing {@code page}, or {@code null}. */
    private Side sideShowing(Page page) {
        return leftSide.page == page ? leftSide : rightSide.page == page ? rightSide : null;
    }

    /**
     * Opens a page. If the other page already shows this content, the two pages swap their
     * content (each content can only be on one page).
     */
    private void showPage(Side side, Page newPage) {
        Log.info("ui", "Page " + (side == leftSide ? "left" : "right") + ": " + newPage);
        if (side.page == newPage) {
            side.bookmarks.get(newPage).setSelected(true);
            return;
        }
        Side other = side == leftSide ? rightSide : leftSide;
        Page previous = side.page;
        side.page = newPage;
        if (other.page == newPage) {
            other.page = previous;
            other.holder.getChildren().clear(); // release it first, then put it on the other page
            side.holder.getChildren().setAll(content(newPage));
            other.holder.getChildren().setAll(content(previous));
            other.bookmarks.get(previous).setSelected(true);
        } else {
            side.holder.getChildren().setAll(content(newPage));
        }
        side.bookmarks.get(newPage).setSelected(true);
    }

    /** Content of a page, brought up to date (created the first time). */
    private Node content(Page page) {
        Person person = personList.getSelected();
        return switch (page) {
            case PERSON -> {
                personView.show(person);
                yield personView;
            }
            case TREE -> {
                treeView.show(person);
                yield treeView;
            }
            case MAP -> {
                if (mapPane == null) {
                    mapPane = new MapPane(tree, images, personList::select, places -> {
                        if (tree.setPlaceCoordinates(places)) {
                            afterChange(null);
                        }
                    });
                }
                mapPane.activate(person);
                yield mapPane;
            }
            case CALENDAR -> {
                if (calendarView == null) {
                    calendarView = new CalendarView(personList::getPersons, images,
                            p -> jumpToPerson(Page.CALENDAR, p));
                } else {
                    calendarView.refresh();
                }
                yield calendarView;
            }
            case LIST -> {
                if (listPage == null) {
                    listPage = new PersonListPane(tree);
                    // a selection selects the person (e.g. in the family tree); the list stays open
                    listPage.setOnSelect(p -> {
                        if (!syncingListPage && p != null) {
                            personList.select(p);
                        }
                    });
                } else {
                    listPage.reload();
                }
                syncListPage(person);
                yield listPage;
            }
            case MEDIA -> {
                if (galleryView == null) {
                    galleryView = images.galleryView(p -> jumpToPerson(Page.MEDIA, p));
                } else {
                    galleryView.refresh();
                }
                yield galleryView;
            }
        };
    }

    /** Marks the selected person in the "List" page without reporting the selection again. */
    private void syncListPage(Person person) {
        if (listPage != null && person != null && listPage.getSelected() != person) {
            syncingListPage = true;
            listPage.select(person);
            syncingListPage = false;
        }
    }

    /**
     * Jumps to a person from the calendar or media: if "Person" is not open on any page, it is
     * opened on the page of the calendar or media.
     */
    private void jumpToPerson(Page from, Person person) {
        Side side = sideShowing(from);
        if (sideShowing(Page.PERSON) == null && side != null) {
            showPage(side, Page.PERSON);
        }
        personList.select(person);
    }

    /**
     * Updates the open pages after changes (the others are updated when they are opened).
     */
    private void refreshSideWindows() {
        for (Side side : List.of(leftSide, rightSide)) {
            switch (side.page) {
                case TREE -> treeView.refresh();
                case MAP -> mapPane.refresh();
                case CALENDAR -> calendarView.refresh();
                case MEDIA -> galleryView.refresh();
                case LIST -> listPage.reload();
                default -> { }
            }
        }
    }

    // --- Editing ------------------------------------------------------------------

    private void edit(Person person) {
        int imageCount = images.mediaOf(person).size();
        Log.info("edit", "Edit dialog opened for " + person.getId());
        Optional<PersonEditDialog.Result> edited =
                new PersonEditDialog(stage, person, imageCount, images.portraitSupport(person)).showAndWait();
        if (edited.isEmpty()) {
            Log.info("edit", "Edit dialog cancelled");
        }
        edited.ifPresent(result -> {
            Set<Conflict.Type> removeLinks = EnumSet.noneOf(Conflict.Type.class);
            Optional<PersonData> data = resolveConflicts(person, result.data(), removeLinks);
            if (data.isEmpty()) {
                Log.info("edit", "Edit cancelled at a conflict question");
                return; // cancel: change nothing at all
            }
            List<MediaItem> newImages = images.importFor(person, result.newImages());
            if (newImages == null) {
                return; // error while copying the media: change nothing
            }
            Consumer<ChronicleData> imageEdit = newImages.isEmpty() ? null : d -> newImages.forEach(d::addMediaItem);
            if (portraitChanged(person, result.portrait())) {
                Consumer<ChronicleData> portraitEdit = MediaActions.portraitEdit(person, result.portrait());
                imageEdit = imageEdit == null ? portraitEdit : imageEdit.andThen(portraitEdit);
            }
            boolean changed = tree.updatePerson(person, data.get(), removeLinks, imageEdit);
            Log.info("edit", "Person " + person.getId() + (changed ? " changed" : " unchanged") + ": "
                    + newImages.size() + " new media, portrait changed " + (result.portrait() != null)
                    + ", conflicts resolved " + removeLinks);
            if (changed) {
                afterChange(person);
            }
            List<MediaItem> newPictures = newImages.stream().filter(MediaItem::isImage).toList();
            if (!newPictures.isEmpty()) {
                images.open(newPictures, 0); // tag the person's spot on the new images
            }
        });
    }

    /** {@code true} if the choice in the dialog actually changes the stored portrait. */
    private boolean portraitChanged(Person person, PersonEditDialog.PortraitChange change) {
        if (change == null) {
            return false;
        }
        return !Objects.equals(change.portrait(), tree.getChronicleData().getPortrait(person.getId()))
                || change.newImage() != null;
    }

    /**
     * Asks for every newly arising conflict how it should be resolved.
     *
     * @param removeLinks receives the conflict types whose contradicting links should be
     *                    removed
     * @return the possibly adjusted data, or empty on "Cancel"
     */
    private Optional<PersonData> resolveConflicts(Person person, PersonData data, Set<Conflict.Type> removeLinks) {
        for (Conflict conflict : tree.findNewConflicts(person, data)) {
            Optional<Conflict.Resolution> resolution = ConflictDialog.ask(stage, conflict);
            if (resolution.isEmpty()) {
                return Optional.empty();
            }
            switch (resolution.get()) {
                case FLAG_IS_RIGHT -> removeLinks.add(conflict.type());
                case ENTRIES_ARE_RIGHT -> data = conflict.type() == Conflict.Type.NO_CHILDREN
                        ? data.withNoChildren(false)
                        : data.withNoSiblings(false);
                case KEEP_BOTH -> {
                }
            }
        }
        return Optional.of(data);
    }

    private void undo() {
        if (tree.canUndo()) {
            Person person = tree.undo();
            Log.info("edit", "Undo" + (person == null ? "" : " (" + person.getId() + ")"));
            afterChange(person);
        }
    }

    private void redo() {
        if (tree.canRedo()) {
            Person person = tree.redo();
            Log.info("edit", "Redo" + (person == null ? "" : " (" + person.getId() + ")"));
            afterChange(person);
        }
    }

    /**
     * After a change (also undo/redo): write the working copy, re-sort the list and show the
     * affected (otherwise the previously selected) person.
     */
    private void afterChange(Person person) {
        writeWorkingCopy();
        Person shown = person != null ? person : personList.getSelected();
        personList.reload();
        if (shown != null) {
            personList.select(shown);
            personView.show(shown);
        } else {
            personView.refresh();
        }
        refreshSideWindows();
        updateTitle();
    }

    /** After changes to media: write the working copy, update the display. */
    private void afterMediaChange() {
        writeWorkingCopy();
        personView.refresh();
        refreshSideWindows();
        updateTitle();
    }

    private void writeWorkingCopy() {
        long started = System.nanoTime();
        try {
            file.writeWorkingCopy();
            Log.debug("file", "Working copy written in " + Log.millisSince(started) + " ms");
        } catch (IOException e) {
            Dialogs.error(stage, Texts.get("main.workingCopyFailed"),
                    Texts.get("main.workingCopyFailedText", file.getWorkingDirectory()), e);
        }
    }

    /**
     * Title with file name and a hint at unsaved changes; also updates "Save" in the
     * menu and the "Undo" and "Redo" buttons.
     */
    private void updateTitle() {
        String fileName = file.getFile().getFileName().toString();
        stage.setTitle(Texts.get(file.isModified() ? "main.titleUnsaved" : "main.title", fileName));
        saveItem.setDisable(!file.isModified());

        undoButton.setDisable(!tree.canUndo());
        String undoShortcut = Shortcuts.of(KeyCode.Z).getDisplayText();
        undoButton.getTooltip().setText(tree.canUndo()
                ? Texts.get("main.undoWhat", EditText.of(tree.getUndoDescription()), undoShortcut)
                : Texts.get("main.undo", undoShortcut));
        redoButton.setDisable(!tree.canRedo());
        String redoShortcut = Shortcuts.of(KeyCode.Y).getDisplayText();
        redoButton.getTooltip().setText(tree.canRedo()
                ? Texts.get("main.redoWhat", EditText.of(tree.getRedoDescription()), redoShortcut)
                : Texts.get("main.redo", redoShortcut));
    }

    /** Curved arrow to the left (Material Icons "undo", Apache License 2.0). */
    private static final String UNDO_ICON = "M12.5 8c-2.65 0-5.05.99-6.9 2.6L2 7v9h9l-3.62-3.62"
            + "c1.39-1.16 3.16-1.88 5.12-1.88 3.54 0 6.55 2.31 7.6 5.5l2.37-.78C21.08 11.03 17.15 8 12.5 8z";
    /** Curved arrow to the right (Material Icons "redo", Apache License 2.0). */
    private static final String REDO_ICON = "M18.4 10.6C16.55 8.99 14.15 8 11.5 8c-4.65 0-8.58 3.03-9.96 7.22"
            + "L3.9 16c1.05-3.19 4.05-5.5 7.6-5.5 1.95 0 3.73.72 5.12 1.88L13 16h9V7l-3.6 3.6z";

    private static Button historyButton(String icon) {
        SVGPath arrow = Styles.style(new SVGPath(), "edit-icon");
        arrow.setContent(icon);
        arrow.setScaleX(0.8);
        arrow.setScaleY(0.8);
        Button button = new Button();
        button.setGraphic(new Group(arrow));
        button.setTooltip(new Tooltip());
        button.setFocusTraversable(false);
        return button;
    }
}
