package cjherm.familytreeviewer.ui.main;

import cjherm.familytreeviewer.chronicle.Backups;
import cjherm.familytreeviewer.chronicle.ChronicleDocument;
import cjherm.familytreeviewer.chronicle.MediaFiles;
import cjherm.familytreeviewer.config.AppSettings;
import cjherm.familytreeviewer.log.Log;
import cjherm.familytreeviewer.model.FamilyTree;
import cjherm.familytreeviewer.model.Person;
import cjherm.familytreeviewer.texts.Texts;
import cjherm.familytreeviewer.ui.common.ChronicleFileChooser;
import cjherm.familytreeviewer.ui.common.Dialogs;
import cjherm.familytreeviewer.ui.common.Shortcuts;
import cjherm.familytreeviewer.ui.common.Theme;
import cjherm.familytreeviewer.ui.common.Toast;
import cjherm.familytreeviewer.ui.common.Styles;
import cjherm.familytreeviewer.ui.export.GedcomExportDialog;
import cjherm.familytreeviewer.ui.export.PdfExportDialog;
import cjherm.familytreeviewer.ui.help.Help;
import cjherm.familytreeviewer.ui.media.MediaActions;
import cjherm.familytreeviewer.ui.person.PersonListPane;
import cjherm.familytreeviewer.ui.person.PersonSearchField;
import cjherm.familytreeviewer.ui.person.PersonView;
import cjherm.familytreeviewer.ui.settings.SettingsDialog;
import cjherm.familytreeviewer.ui.tree.FamilyTreeView;
import cjherm.familytreeviewer.update.Updater;
import cjherm.familytreeviewer.windows.Restart;
import javafx.application.Platform;
import javafx.geometry.Pos;
import javafx.geometry.Rectangle2D;
import javafx.scene.Scene;
import javafx.scene.control.Alert;
import javafx.scene.control.ButtonBar;
import javafx.scene.control.ButtonType;
import javafx.scene.input.KeyCode;
import javafx.scene.layout.BorderPane;
import javafx.scene.layout.HBox;
import javafx.scene.layout.Priority;
import javafx.scene.layout.VBox;
import javafx.stage.Screen;
import javafx.stage.Stage;
import javafx.stage.Window;

import java.io.File;
import java.io.IOException;
import java.nio.file.Path;
import java.util.List;
import java.util.Map;
import java.util.Optional;
import java.util.concurrent.ThreadLocalRandom;
import java.util.function.BiConsumer;
import java.util.function.BiPredicate;
import java.util.function.Consumer;
import java.util.function.Predicate;

/**
 * Main window: on top "Chronicle" (menu), the person search, undo and redo, below two pages in A4 portrait format
 * ({@link BookPages}) whose content is chosen by the bookmarks (initially the family tree around the
 * selected person on the left, their details on the right). On opening, the person last selected in
 * the chronicle is shown, otherwise a random one.
 * <p>
 * Changes go straight into the working copy of the file; "Save" transfers them into the
 * original (see {@link DocumentSaver}). Before closing and before opening another file, the user
 * is asked about unsaved changes. This class wires the parts: {@link ChronicleMenu}, {@link BookPages},
 * {@link EditFlow}, {@link UndoButtons}.
 */
public class MainWindow {

    /** Minimum size of the window content (without border and title bar), as the user wished. */
    private static final double MIN_CONTENT_WIDTH = 1280;
    private static final double MIN_CONTENT_HEIGHT = 960;
    /** Height of the toolbar including its lower edge (see {@code .toolbar} in app.css). */
    private static final double TOOLBAR_HEIGHT = 59;

    private final Stage stage;
    private final ChronicleDocument file;
    private final FamilyTree tree;
    private final BiPredicate<File, Stage> onOpenFile;
    private final Predicate<Stage> onNewFile;
    private final BiConsumer<Window, Consumer<Updater.Staged>> autoUpdateCheck;
    private final DocumentSaver saver;
    /**
     * The user chose to delete this empty new chronicle (see {@link #confirmClose}); done only when the window
     * really closes, so a later "Cancel" keeps it.
     */
    private boolean deleteWhenClosed;
    private final MediaActions images;

    private final PersonListPane personList;
    private final PersonView personView;
    private final FamilyTreeView treeView;
    private final BookPages pages;
    private final ChronicleMenu menu;
    private final EditFlow editFlow;
    private final OnThisDayWindow onThisDay;
    /** The open book with the ribbon; created in {@link #show(String)}. */
    private PagesPane pagesPane;
    /** The chronicle's file as of the last save, to notice when it gets another one. */
    private Path knownFile;
    private final UndoButtons undoButtons = new UndoButtons(this::undo, this::redo);

    /**
     * @param onOpenFile      opens another file (second argument: this window as owner for error
     *                        messages); returns {@code true} on success, then this window closes
     * @param onNewFile       creates a new chronicle (argument: this window as owner); {@code true} on success,
     *                        then this window closes
     * @param autoUpdateCheck the automatic update check of the app (runs once per program start), with
     *                        this window as owner and the action that installs an update
     */
    public MainWindow(Stage stage, ChronicleDocument file, BiPredicate<File, Stage> onOpenFile,
                      Predicate<Stage> onNewFile, BiConsumer<Window, Consumer<Updater.Staged>> autoUpdateCheck) {
        this.stage = stage;
        this.file = file;
        this.tree = file.getTree();
        this.onOpenFile = onOpenFile;
        this.onNewFile = onNewFile;
        this.autoUpdateCheck = autoUpdateCheck;
        this.saver = new DocumentSaver(stage, file, this::afterSave);
        this.knownFile = file.getFile();

        this.personList = new PersonListPane(tree);
        this.images = new MediaActions(stage, file, personList::getPersons, this::afterMediaChange,
                personList::select);
        this.editFlow = new EditFlow(stage, file, images, this::afterChange);
        this.personView = new PersonView(personList::select, editFlow::edit, editFlow, images,
                () -> ChroniclePreferencesFlow.of(tree).nameDays(), AppSettings::isLifeText);
        this.treeView = new FamilyTreeView(tree, images, personList::select, editFlow, true);
        this.pages = new BookPages(stage, tree, images, personList, personView, treeView, () -> afterChange(null),
                () -> ChroniclePreferencesFlow.of(tree).nameDays(), file.getChronicleId());
        personView.setOnShowPlace(pages::showPlace);
        personList.setOnSelect(person -> {
            Log.debug("ui", "Person shown: " + (person == null ? "-" : person.getId()));
            personView.show(person);
            treeView.show(person);
            pages.personShown(person);
            updateRibbon();
            if (person != null) {
                AppSettings.setLastPerson(file.getChronicleId(), person.getId());
            }
        });
        personView.setHasPersons(() -> !tree.getPersons().isEmpty());
        this.onThisDay = new OnThisDayWindow(stage, tree, file.getChronicleId(), images, personList::select);
        this.menu = new ChronicleMenu(new ChronicleMenu.Actions(this::newFile, this::openFile, saver::save, saver::saveAs,
                this::importChronicle, this::restoreBackup,
                () -> file.getFormat() == ChronicleDocument.Format.CHRONICLE && Backups.exist(file.getFile()),
                () -> GedcomExportDialog.show(stage, file), this::exportPdf,
                () -> !tree.getPersons().isEmpty(), images::addMedia, onThisDay::show,
                this::openChroniclePreferences, this::openSettings, () -> Help.showManual(stage),
                () -> AboutDialog.show(stage), this::exit));
    }

    public void show() {
        show(null);
    }

    /** @param bookmarkedId ID of the bookmarked person to show, or {@code null} for the one last selected */
    public void show(String bookmarkedId) {
        tree.setMaxUndoSteps(AppSettings.getMaxUndoSteps());
        PersonSearchField search = new PersonSearchField(personList::getPersons, personList::select);
        HBox toolbar = new HBox(10, Help.on(menu.button(), "chronicle-menu"), Help.on(search.withIcon(), "person-search"),
                Help.button("main-window"), Help.on(undoButtons.undo, "undo-redo"), Help.on(undoButtons.redo, "undo-redo"));
        toolbar.setAlignment(Pos.CENTER);
        Styles.style(toolbar, "toolbar"); // leather strip above the desk
        pagesPane = pages.create();
        pagesPane.setOnRibbonClicked(this::toggleBookmark);
        restorePages();
        boolean bookmarked = bookmarkedId != null && tree.getPerson(bookmarkedId) != null;
        if (bookmarked) {
            pages.openPersonPage();
        }
        VBox.setVgrow(pagesPane, Priority.ALWAYS);
        BorderPane root = new BorderPane(new VBox(toolbar, pagesPane));
        Styles.style(root, Theme.BOOK_WINDOW); // the open book; every other window is a sheet of its paper
        updateTitle();
        // pages as high as the screen allows (leave room for the title bar and the toolbar)
        Rectangle2D screen = Screen.getPrimary().getVisualBounds();
        double[] size = PagesPane.sizeForPageHeight(screen.getHeight() * 0.9 - 100);
        double width = Math.max(MIN_CONTENT_WIDTH, Math.min(size[0], screen.getWidth() * 0.95));
        double height = Math.max(MIN_CONTENT_HEIGHT, size[1] + TOOLBAR_HEIGHT);
        Scene scene = new Scene(root, width, height);
        menu.registerShortcuts(scene);
        scene.getAccelerators().put(Shortcuts.of(KeyCode.Z), this::undo);
        scene.getAccelerators().put(Shortcuts.of(KeyCode.Y), this::redo);
        stage.setScene(scene);
        stage.setOnCloseRequest(e -> {
            if (!confirmClose()) {
                e.consume();
            }
        });
        stage.setOnHidden(e -> closeFile());
        stage.show();
        // do not preselect the search field (JavaFX otherwise focuses the first input field), so its
        // prompt text "Search person…" is visible
        root.requestFocus();
        // minimum content size: 1280 × 960, and the pages not smaller than PagesPane.MIN_PAGE_WIDTH
        stage.setMinWidth(stage.getWidth() - stage.getScene().getWidth()
                + Math.max(MIN_CONTENT_WIDTH, root.minWidth(-1)));
        stage.setMinHeight(stage.getHeight() - stage.getScene().getHeight()
                + Math.max(MIN_CONTENT_HEIGHT, root.minHeight(-1)));
        Person start = StartPerson.choose(tree,
                bookmarked ? bookmarkedId : AppSettings.getLastPerson(file.getChronicleId()),
                ThreadLocalRandom.current()::nextInt);
        if (start != null) {
            personList.select(start);
        } else {
            // no persons (new chronicle): both pages offer to add the first one
            personView.show(null);
            treeView.show(null);
        }
        Log.info("ui", "Main window shown, " + (int) stage.getWidth() + "x" + (int) stage.getHeight());
        // after a crash: the edit dialog that was open, with its inputs
        Optional<Map<String, String>> draft = file.readDraft();
        if (draft.isPresent()) {
            Platform.runLater(() -> editFlow.restoreDraft(draft.get(), personList::select));
        } else if ((file.isNew() || file.isWrittenInThisSession()) && tree.getPersons().isEmpty()) {
            Platform.runLater(editFlow::addUnrelated); // a new chronicle starts with its first person
        }
        if (file.getConvertedMedia() > 0) {
            Platform.runLater(this::showConvertedMedia);
        } else if (draft.isEmpty()) {
            Platform.runLater(onThisDay::showOnOpening); // otherwise at the next opening
        }
        autoUpdateCheck.accept(stage, this::installUpdate);
    }

    /** The two pages of the last time in this chronicle (user's wish 2026-12-18); remembers every change. */
    private void restorePages() {
        String stored = AppSettings.getLastPages(file.getChronicleId());
        if (stored != null) {
            String[] parts = stored.split(",");
            Page left = parts.length == 2 ? Page.parse(parts[0]) : null;
            Page right = parts.length == 2 ? Page.parse(parts[1]) : null;
            if (left != null && right != null) {
                pages.showPages(left, right);
            }
        }
        pages.setOnPagesChanged((left, right) -> {
            AppSettings.setLastPages(file.getChronicleId(), left.name() + "," + right.name());
        });
    }

    // --- Bookmark ------------------------------------------------------------------

    /** Whether the bookmark lies at this person of this chronicle. */
    private boolean isBookmarked(Person person) {
        AppSettings.Bookmark bookmark = AppSettings.getBookmark();
        return person != null && isBookmarkIn(bookmark, file.getFile()) && bookmark.personId().equals(person.getId());
    }

    private static boolean isBookmarkIn(AppSettings.Bookmark bookmark, Path chronicle) {
        return bookmark != null && chronicle != null && bookmark.file().toPath().equals(chronicle.toAbsolutePath());
    }

    /**
     * The ribbon only shows at the bookmarked person, like a ribbon between the pages of a book; the bookmarks
     * with their first name show next to the pages that are not their person page.
     */
    private void updateRibbon() {
        if (pagesPane != null) {
            Person person = personList.getSelected();
            pagesPane.setRibbon(person != null, isBookmarked(person));
            AppSettings.Bookmark bookmark = AppSettings.getBookmark();
            pages.setBookmarkedPerson(isBookmarkIn(bookmark, file.getFile())
                    ? tree.getPerson(bookmark.personId()) : null);
        }
    }

    /** Click on the ribbon: bookmarks the selected person (moving the bookmark there) or removes the bookmark. */
    private void toggleBookmark() {
        Person person = personList.getSelected();
        if (person == null) {
            return;
        }
        if (isBookmarked(person)) {
            AppSettings.setBookmark(null);
            Log.info("ui", "Bookmark removed");
        } else if (file.getFile() == null) {
            Toast.show(stage, Texts.get("main.bookmarkUnsaved")); // nothing to open at the next start yet
        } else {
            AppSettings.setBookmark(new AppSettings.Bookmark(file.getFile().toFile(), person.getId()));
            Log.info("ui", "Bookmark set: " + person.getId());
        }
        updateRibbon();
    }

    /** After saving: the bookmark goes along when the chronicle has got another file ("Save as"). */
    private void afterSave() {
        Path now = file.getFile();
        AppSettings.Bookmark bookmark = AppSettings.getBookmark();
        if (now != null && !now.equals(knownFile) && isBookmarkIn(bookmark, knownFile)) {
            AppSettings.setBookmark(new AppSettings.Bookmark(now.toFile(), bookmark.personId()));
            Log.info("ui", "Bookmark moved to the new file");
        }
        knownFile = now;
        updateTitle();
        updateRibbon();
    }

    // --- Menu actions ------------------------------------------------------------

    /** A new, empty chronicle in its own window (after asking about unsaved changes here). */
    private void newFile() {
        if (confirmClose() && onNewFile.test(stage)) {
            stage.close();
        } else {
            deleteWhenClosed = false; // stays open
        }
    }

    /**
     * Before this chronicle is closed: asks about unsaved changes and, for a chronicle created in this program start
     * that is still empty, whether to keep it (user's wish 2026-12-21).
     *
     * @return {@code false} if it stays open ("Cancel")
     */
    private boolean confirmClose() {
        if (!saver.confirmUnsavedChanges()) {
            return false;
        }
        deleteWhenClosed = isEmptyNewChronicle() && !askKeepEmpty();
        return true;
    }

    private boolean isEmptyNewChronicle() {
        return file.isWrittenInThisSession() && file.getFile() != null && tree.getPersons().isEmpty()
                && file.getData().getMediaItems().isEmpty();
    }

    /**
     * An older chronicle held its media inside the file: they now go into the media folder next to it (user's
     * decision 2026-12-21); saving makes the chronicle file small.
     */
    private void showConvertedMedia() {
        int count = file.getConvertedMedia();
        Log.info("file", "Media of an older chronicle moved to the media folder: " + count);
        Path folder = file.getFile().resolveSibling(MediaFiles.MEDIA_FOLDER);
        Dialogs.ask(stage, Alert.AlertType.INFORMATION, Texts.get("convertedMedia.title"),
                Texts.get("convertedMedia.header"),
                ChronicleNameDialog.message(Texts.get("convertedMedia.text", folder)), ButtonType.OK);
    }

    /** "Chronicle "X" is empty. Keep it?"; closing the question keeps it. @return {@code true} = keep */
    private boolean askKeepEmpty() {
        String name = file.getFile().getFileName().toString().replaceFirst("\\.[^.]*$", "");
        ButtonType keep = Dialogs.button(Texts.get("emptyChronicle.keep"), ButtonBar.ButtonData.CANCEL_CLOSE);
        ButtonType delete = Dialogs.dangerButton(Texts.get("emptyChronicle.delete"), ButtonBar.ButtonData.OK_DONE);
        ButtonType answer = Dialogs.askSafely(stage, Alert.AlertType.CONFIRMATION, Texts.get("emptyChronicle.keepTitle"),
                Texts.get("emptyChronicle.keepHeader", name), Texts.get("emptyChronicle.keepText",
                        file.getFile().getParent()), keep, delete, keep);
        Log.info("file", "Empty new chronicle: user chose " + (answer == delete ? "delete" : "keep"));
        return answer != delete;
    }

    /** Closes the chronicle (removes the working copy) and deletes it if the user chose so. */
    private void closeFile() {
        file.close();
        if (deleteWhenClosed) {
            deleteWhenClosed = false;
            try {
                ChronicleDocument.deleteChronicleFile(file.getFile());
                Log.info("file", "Empty chronicle deleted: " + Log.path(file.getFile()));
            } catch (IOException e) {
                Log.warn("file", "Empty chronicle not deleted: " + Log.path(file.getFile()), e);
            }
        }
    }

    private void openFile() {
        File selected = ChronicleFileChooser.showOpenDialog(stage, ChronicleNameDialog.baseFolder());
        if (selected == null) {
            return;
        }
        boolean same = selected.toPath().toAbsolutePath().normalize().equals(file.getFile());
        // reloading the same file never asks whether to keep it: it is opened again
        if (same ? !saver.confirmUnsavedChanges() : !confirmClose()) {
            return;
        }
        if (same) {
            // reloading the same file: close it first, otherwise it still counts as open
            stage.hide();
            onOpenFile.test(selected, null);
        } else if (onOpenFile.test(selected, stage)) {
            stage.close();
        } else {
            deleteWhenClosed = false; // stays open
        }
    }

    /**
     * Replaces this chronicle with one of its backups (the current file is kept as a backup) and opens it again.
     * Unsaved changes are asked about first.
     */
    private void restoreBackup() {
        Path chronicle = file.getFile();
        List<Backups.Backup> backups;
        try {
            backups = Backups.list(chronicle);
        } catch (IOException e) {
            Dialogs.error(stage, e, "backup.title", "backup.listFailed");
            return;
        }
        if (backups.isEmpty()) {
            return;
        }
        Optional<Backups.Backup> chosen = BackupFlow.choose(stage, backups, Texts.get("backup.header"),
                Texts.get("backup.text", Backups.KEEP, chronicle.getFileName(), Backups.FOLDER));
        if (chosen.isEmpty() || !saver.confirmUnsavedChanges()) {
            return;
        }
        stage.hide(); // closes the chronicle, so its file is free
        BackupFlow.restore(null, chosen.get(), chronicle, true);
        onOpenFile.test(chronicle.toFile(), null); // the restored file, or the old one if restoring failed
    }

    /** Starts the update (after asking about unsaved changes) and exits; it restarts the program. */
    private void installUpdate(Updater.Staged staged) {
        if (!confirmClose()) {
            return; // downloaded again next time
        }
        if (!UpdateInstall.start(stage, staged)) {
            deleteWhenClosed = false; // stays open
            return;
        }
        closeFile();
        Platform.exit();
    }

    private void exit() {
        if (confirmClose()) {
            closeFile();
            Platform.exit();
        }
    }

    /** Adds another chronicle or GEDCOM file to this one (one undo step) and shows its first person. */
    private void importChronicle() {
        ImportFlow.run(stage, file).ifPresent(imported -> {
            afterChange(imported.first());
            pages.refresh();
        });
    }

    /** A person or a calendar as a PDF; suggests what is open in the book. */
    private void exportPdf() {
        PdfExportDialog.show(stage, file, personList.getPersons(), personList.getSelected(),
                pages.isOpen(Page.CALENDAR) && !pages.isOpen(Page.PERSON), pages.calendarFilter(),
                ChroniclePreferencesFlow.of(tree).nameDays(), AppSettings.isLifeText());
    }

    /** The Chronicle Preferences of this chronicle; a change is one undo step. */
    private void openChroniclePreferences() {
        if (ChroniclePreferencesFlow.edit(stage, tree)) {
            afterChange(null);
            pages.refresh();
        }
    }

    private void openSettings() {
        SettingsDialog dialog = new SettingsDialog(stage);
        boolean saved = dialog.showAndWait().orElse(false);
        if (dialog.stagedUpdate() != null) {
            installUpdate(dialog.stagedUpdate());
            return;
        }
        if (saved) {
            tree.setMaxUndoSteps(AppSettings.getMaxUndoSteps());
            personView.refresh();
            pages.refresh();
            updateTitle();
            pages.updateMapBookmarks();
            updateRibbon(); // "Open … automatically" switched off removes the bookmark
        }
        if (dialog.restartRequested()) {
            restart();
        }
    }

    /**
     * Restarts the program (after asking about unsaved changes) and opens this chronicle again; on "Cancel" it
     * stays open and the new setting applies at the next start.
     */
    private void restart() {
        if (!confirmClose()) {
            Log.info("app", "Restart cancelled");
            return;
        }
        Log.info("app", "Restarting");
        // read after saving: "Save as" may have given it a new file; a deleted empty one is not opened again
        Restart.request(deleteWhenClosed ? null : file.getFile());
        closeFile();
        Platform.exit();
    }

    // --- Changes -------------------------------------------------------------------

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
     * affected (otherwise the previously selected) person; if that one no longer exists (deleted, or added and
     * undone), the first one in the list.
     */
    private void afterChange(Person person) {
        writeWorkingCopy();
        Person shown = person != null ? person : personList.getSelected();
        if (shown != null && tree.getPerson(shown.getId()) != shown) {
            shown = null;
        }
        personList.reload();
        if (shown == null) {
            shown = StartPerson.choose(tree, null, count -> 0);
        }
        if (shown != null) {
            personList.select(shown);
            personView.show(shown);
        } else {
            personView.show(null);
            treeView.show(null); // e.g. the first person undone: offer to add one again
        }
        pages.refresh();
        updateTitle();
        updateRibbon();
    }

    /** After changes to media: write the working copy, update the display. */
    private void afterMediaChange() {
        writeWorkingCopy();
        personView.refresh();
        pages.refresh();
        updateTitle();
    }

    private void writeWorkingCopy() {
        long started = System.nanoTime();
        try {
            file.writeWorkingCopy();
            Log.debug("file", "Working copy written in " + Log.millisSince(started) + " ms");
        } catch (IOException e) {
            // the change is in memory; only the crash protection is missing, so saving soon is the remedy
            Log.error("file", "Working copy could not be written", e);
            ButtonType saveNow = Dialogs.button(Texts.get("autosave.saveNow"), ButtonBar.ButtonData.OK_DONE);
            ButtonType later = Dialogs.button(Texts.get("common.later"), ButtonBar.ButtonData.CANCEL_CLOSE);
            if (Dialogs.ask(stage, Alert.AlertType.WARNING, Texts.get("autosave.failedTitle"),
                    Texts.get("autosave.failedHeader"), Texts.get("autosave.failedText"), saveNow, later) == saveNow) {
                saver.save();
            }
        }
    }

    /**
     * Title with file name and a hint at unsaved changes; also updates "Save" in the
     * menu and the "Undo" and "Redo" buttons.
     */
    private void updateTitle() {
        String fileName = DocumentSaver.displayName(file);
        stage.setTitle(Texts.get(file.isModified() ? "main.titleUnsaved" : "main.title", fileName));
        menu.setSaveEnabled(file.isModified());
        undoButtons.update(tree);
    }
}
