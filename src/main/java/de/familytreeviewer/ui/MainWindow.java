package de.familytreeviewer.ui;

import de.familytreeviewer.AppSettings;
import de.familytreeviewer.model.ChronikData;
import de.familytreeviewer.model.ChronikDocument;
import de.familytreeviewer.model.ChronikImage;
import de.familytreeviewer.model.Conflict;
import de.familytreeviewer.model.FamilyTree;
import de.familytreeviewer.model.Person;
import de.familytreeviewer.model.PersonData;
import javafx.application.Platform;
import javafx.geometry.Rectangle2D;
import javafx.scene.Group;
import javafx.scene.Node;
import javafx.scene.Scene;
import javafx.scene.control.CheckMenuItem;
import javafx.scene.control.Menu;
import javafx.scene.control.MenuBar;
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
 * Hauptfenster: Menüleiste und zwei Seiten im A4-Hochformat ({@link PagesPane}): links der
 * Stammbaum um die gewählte Person, rechts ihre Angaben. Die Personenliste steht im eigenen
 * Fenster ({@link PersonListWindow}). Beim Öffnen wird die zuletzt gewählte Person der Chronik
 * gezeigt, sonst eine zufällige.
 * <p>
 * Änderungen landen sofort in der Arbeitskopie der Datei; „Speichern“ überträgt sie ins
 * Original (siehe {@link DocumentSaver}). Vor dem Schließen und vor dem Öffnen einer anderen
 * Datei wird bei ungespeicherten Änderungen nachgefragt.
 */
public class MainWindow {

    /** Mindestgröße des Fensterinhalts (ohne Rahmen und Titelleiste), auf Wunsch des Nutzers. */
    private static final double MIN_CONTENT_WIDTH = 1280;
    private static final double MIN_CONTENT_HEIGHT = 960;

    private final Stage stage;
    private final ChronikDocument file;
    private final FamilyTree tree;
    private final BiPredicate<File, Stage> onOpenFile;
    private final DocumentSaver saver;
    private final ImageActions images;

    private final PersonListPane personList;
    private final PersonView personView;
    private final FamilyTreeView treeView;
    private final PersonListWindow personListWindow;
    private FamilyTreeWindow familyTree;

    /** Was die rechte Seite zeigt; gewählt über die Lesezeichen an ihrer rechten Kante. */
    private enum Page {
        PERSON("Person"), MAP("Karte"), CALENDAR("Kalender"), MEDIA("Medien");

        private final String title;

        Page(String title) {
            this.title = title;
        }
    }

    private final StackPane rightPage = new StackPane();
    private final Map<Page, ToggleButton> bookmarks = new EnumMap<>(Page.class);
    private Page page = Page.PERSON;
    // erst beim ersten Aufschlagen erzeugt (die Karte lädt erst dann etwas aus dem Internet)
    private MapPane mapPane;
    private CalendarView calendarView;
    private GalleryView galleryView;

    private MenuItem saveItem;
    private MenuItem undoItem;
    private MenuItem redoItem;

    /**
     * @param onOpenFile öffnet eine weitere Datei (zweites Argument: dieses Fenster als Besitzer
     *                   für Fehlermeldungen); liefert {@code true} bei Erfolg, dann schließt
     *                   sich dieses Fenster
     */
    public MainWindow(Stage stage, ChronikDocument file, BiPredicate<File, Stage> onOpenFile) {
        this.stage = stage;
        this.file = file;
        this.tree = file.getTree();
        this.onOpenFile = onOpenFile;
        this.saver = new DocumentSaver(stage, file, this::updateTitle);

        this.personList = new PersonListPane(tree);
        this.images = new ImageActions(stage, file, personList::getPersons, this::afterImageChange,
                personList::select);
        this.personView = new PersonView(personList::select, this::edit, images);
        personView.setOnShowPlace((what, event) -> {
            showPage(Page.MAP);
            mapPane.showPlace(personList.getSelected(), what, event);
        });
        this.treeView = new FamilyTreeView(tree, images, personList::select, true);
        personList.setOnSelect(this::showPerson);
        this.personListWindow = new PersonListWindow(stage, personList);
    }

    public void show() {
        tree.setMaxUndoSteps(AppSettings.getMaxUndoSteps());
        rightPage.getChildren().setAll(personView);
        BorderPane root = new BorderPane(new PagesPane(treeView, rightPage, createBookmarks()));
        root.setTop(createMenuBar());
        updateTitle();
        // Seiten so hoch, wie der Bildschirm es erlaubt (Platz für Titel- und Menüleiste lassen)
        Rectangle2D screen = Screen.getPrimary().getVisualBounds();
        double[] size = PagesPane.sizeForPageHeight(screen.getHeight() * 0.9 - 100);
        double width = Math.max(MIN_CONTENT_WIDTH, Math.min(size[0], screen.getWidth() * 0.95));
        double height = Math.max(MIN_CONTENT_HEIGHT, size[1] + 30); // + Menüleiste
        stage.setScene(new Scene(root, width, height));
        stage.setOnCloseRequest(e -> {
            if (!saver.confirmUnsavedChanges()) {
                e.consume();
            }
        });
        stage.setOnHidden(e -> file.close());
        stage.show();
        // Mindestgröße des Inhalts: 1280 × 960, und die Seiten nicht kleiner als PagesPane.MIN_PAGE_WIDTH
        stage.setMinWidth(stage.getWidth() - stage.getScene().getWidth()
                + Math.max(MIN_CONTENT_WIDTH, root.minWidth(-1)));
        stage.setMinHeight(stage.getHeight() - stage.getScene().getHeight()
                + Math.max(MIN_CONTENT_HEIGHT, root.minHeight(-1)));
        Platform.runLater(() -> personListWindow.shareAccelerators(stage.getScene())); // Menüleiste erst dann aufgebaut
        if (AppSettings.isPersonListVisible()) {
            personListWindow.show();
        }
        personList.select(startPerson());
    }

    /** Die zuletzt gewählte Person dieser Chronik, sonst eine zufällige (oder {@code null}). */
    private Person startPerson() {
        String last = AppSettings.getLastPerson(file.getFile());
        Person person = last == null ? null : tree.getPerson(last);
        if (person != null || tree.getPersons().isEmpty()) {
            return person;
        }
        List<Person> all = List.copyOf(tree.getPersons());
        return all.get(ThreadLocalRandom.current().nextInt(all.size()));
    }

    /** Zeigt die Person rechts und stellt sie links im Stammbaum in die Mitte. */
    private void showPerson(Person person) {
        personView.show(person);
        treeView.show(person);
        if (page == Page.MAP) {
            mapPane.update(person);
        }
        if (person != null) {
            AppSettings.setLastPerson(file.getFile(), person.getId());
        }
    }

    // --- Menü ----------------------------------------------------------------------

    private MenuBar createMenuBar() {
        MenuItem newItem = item("Neu", GermanShortcut.of(KeyCode.N), () -> { });
        newItem.setDisable(true); // noch nicht implementiert
        saveItem = item("Speichern", GermanShortcut.of(KeyCode.S), saver::save);

        Menu chronik = new Menu("Chronik");
        chronik.getItems().addAll(
                newItem,
                item("Öffnen …", GermanShortcut.of(KeyCode.O), this::openFile),
                saveItem,
                item("Speichern unter …", GermanShortcut.withShift(KeyCode.S), saver::saveAs),
                item("Exportieren …", GermanShortcut.of(KeyCode.E), () -> GedcomExportDialog.show(stage, file)),
                new SeparatorMenuItem(),
                item("Einstellungen …", null, this::openSettings),
                new SeparatorMenuItem(),
                item("Beenden", null, this::exit));

        undoItem = item("Rückgängig", GermanShortcut.of(KeyCode.Z), this::undo);
        redoItem = item("Wiederholen", GermanShortcut.of(KeyCode.Y), this::redo);
        Menu edit = new Menu("Bearbeiten");
        edit.getItems().addAll(undoItem, redoItem, new SeparatorMenuItem(),
                item("Medien hinzufügen …", null, images::addImages));

        CheckMenuItem personListItem = new CheckMenuItem("Personenliste");
        personListItem.setAccelerator(GermanShortcut.of(KeyCode.L));
        personListItem.setOnAction(e -> setPersonListVisible(personListItem.isSelected()));
        personListWindow.showingProperty().addListener((obs, old, showing) -> personListItem.setSelected(showing));
        Menu view = new Menu("Ansicht");
        view.getItems().addAll(personListItem, new SeparatorMenuItem(),
                item("Person", null, () -> showPage(Page.PERSON)),
                item("Karte", GermanShortcut.of(KeyCode.K), () -> showPage(Page.MAP)),
                item("Kalender", null, () -> showPage(Page.CALENDAR)),
                item("Alle Medien", null, () -> showPage(Page.MEDIA)),
                new SeparatorMenuItem(),
                item("Stammbaum in eigenem Fenster …", GermanShortcut.of(KeyCode.T), this::showFamilyTree));

        return new MenuBar(chronik, edit, view);
    }

    private static MenuItem item(String text, KeyCombination accelerator, Runnable action) {
        MenuItem item = new MenuItem(text);
        item.setAccelerator(accelerator);
        item.setOnAction(e -> action.run());
        return item;
    }

    private void openFile() {
        File selected = ChronikFileChooser.showOpenDialog(stage);
        if (selected == null || !saver.confirmUnsavedChanges()) {
            return;
        }
        if (selected.toPath().toAbsolutePath().normalize().equals(file.getFile())) {
            // Dieselbe Datei neu laden: erst schließen, sonst gilt sie noch als geöffnet.
            stage.hide();
            onOpenFile.test(selected, null);
        } else if (onOpenFile.test(selected, stage)) {
            stage.close();
        }
    }

    private void exit() {
        if (saver.confirmUnsavedChanges()) {
            file.close();
            Platform.exit();
        }
    }

    private void openSettings() {
        if (new SettingsDialog(stage, tree.countNameDays()).showAndWait().orElse(false)) {
            tree.setMaxUndoSteps(AppSettings.getMaxUndoSteps());
            if (!AppSettings.isNameDaysEnabled() && tree.removeNameDays()) {
                afterChange(null);
            } else {
                personView.refresh();
                refreshSideWindows();
            }
            updateTitle();
        }
    }

    // --- Rechte Seite: Person, Karte, Kalender, Medien ---------------------------

    /** Lesezeichen wie bei einem Buch: um 90° gedreht an der rechten Kante der rechten Seite. */
    private Node createBookmarks() {
        ToggleGroup group = new ToggleGroup();
        VBox box = new VBox(4);
        for (Page p : Page.values()) {
            ToggleButton button = new ToggleButton(p.title);
            button.setToggleGroup(group);
            button.setFocusTraversable(false);
            button.setRotate(90); // Schrift von oben nach unten, wie bei Registern
            Styles.style(button, "bookmark");
            // das gewählte Lesezeichen bleibt gewählt (kein „Abwählen“ per Klick)
            button.addEventFilter(MouseEvent.MOUSE_PRESSED, e -> {
                if (button.isSelected()) {
                    e.consume();
                }
            });
            button.setOnAction(e -> showPage(p));
            bookmarks.put(p, button);
            box.getChildren().add(new Group(button)); // Group: die Drehung zählt für das Layout
        }
        bookmarks.get(Page.PERSON).setSelected(true);
        return box;
    }

    /** Schlägt die rechte Seite auf: Person, Karte, Kalender oder Medien. */
    private void showPage(Page newPage) {
        page = newPage;
        bookmarks.get(newPage).setSelected(true);
        Person person = personList.getSelected();
        Node content = switch (newPage) {
            case PERSON -> {
                personView.show(person);
                yield personView;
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
                    calendarView = new CalendarView(personList::getPersons, images, this::jumpToPerson);
                } else {
                    calendarView.refresh();
                }
                yield calendarView;
            }
            case MEDIA -> {
                if (galleryView == null) {
                    galleryView = images.galleryView(this::jumpToPerson);
                } else {
                    galleryView.refresh();
                }
                yield galleryView;
            }
        };
        rightPage.getChildren().setAll(content);
    }

    /** Aus Kalender oder Medien zu einer Person springen: die Seite „Person“ aufschlagen. */
    private void jumpToPerson(Person person) {
        showPage(Page.PERSON);
        personList.select(person);
    }

    /**
     * Öffnet den Stammbaum mit der im Hauptfenster gezeigten Person in der Mitte, oder holt
     * ihn nach vorn und stellt diese Person in die Mitte, wenn er schon offen ist.
     */
    private void showFamilyTree() {
        if (familyTree == null || !familyTree.isShowing()) {
            familyTree = new FamilyTreeWindow(stage, tree, images, personList::select);
        }
        familyTree.show(personList.getSelected());
    }

    /**
     * Aktualisiert den Stammbaum, das Stammbaumfenster und die aufgeschlagene rechte Seite nach
     * Änderungen (die anderen Seiten werden beim Aufschlagen aktualisiert).
     */
    private void refreshSideWindows() {
        treeView.refresh();
        if (familyTree != null && familyTree.isShowing()) {
            familyTree.refresh();
        }
        switch (page) {
            case MAP -> mapPane.refresh();
            case CALENDAR -> calendarView.refresh();
            case MEDIA -> galleryView.refresh();
            default -> { }
        }
    }

    /** Öffnet bzw. schließt das Fenster mit der Personenliste und merkt sich die Wahl. */
    private void setPersonListVisible(boolean visible) {
        AppSettings.setPersonListVisible(visible);
        if (visible) {
            personListWindow.show();
        } else {
            personListWindow.hide();
        }
    }

    // --- Bearbeiten ------------------------------------------------------------------

    private void edit(Person person) {
        int imageCount = images.imagesOf(person).size();
        new PersonEditDialog(stage, person, imageCount, images.portraitSupport(person)).showAndWait().ifPresent(result -> {
            Set<Conflict.Type> removeLinks = EnumSet.noneOf(Conflict.Type.class);
            Optional<PersonData> data = resolveConflicts(person, result.data(), removeLinks);
            if (data.isEmpty()) {
                return; // Abbrechen: gar nichts ändern
            }
            List<ChronikImage> newImages = images.importFor(person, result.newImages());
            if (newImages == null) {
                return; // Fehler beim Kopieren der Medien: nichts ändern
            }
            Consumer<ChronikData> imageEdit = newImages.isEmpty() ? null : d -> newImages.forEach(d::addImage);
            if (portraitChanged(person, result.portrait())) {
                Consumer<ChronikData> portraitEdit = ImageActions.portraitEdit(person, result.portrait());
                imageEdit = imageEdit == null ? portraitEdit : imageEdit.andThen(portraitEdit);
            }
            if (tree.updatePerson(person, data.get(), removeLinks, imageEdit)) {
                afterChange(person);
            }
            List<ChronikImage> newPictures = newImages.stream().filter(ChronikImage::isImage).toList();
            if (!newPictures.isEmpty()) {
                images.open(newPictures, 0); // Stelle der Person auf den neuen Bildern markieren
            }
        });
    }

    /** {@code true}, wenn die Auswahl im Dialog das gespeicherte Porträt tatsächlich ändert. */
    private boolean portraitChanged(Person person, PersonEditDialog.PortraitChange change) {
        if (change == null) {
            return false;
        }
        return !Objects.equals(change.portrait(), tree.getChronikData().getPortrait(person.getId()))
                || change.newImage() != null;
    }

    /**
     * Fragt für jeden neu entstehenden Konflikt nach, wie er aufgelöst werden soll.
     *
     * @param removeLinks erhält die Konfliktarten, deren widersprechende Verknüpfungen
     *                    entfernt werden sollen
     * @return die ggf. angepassten Angaben, oder leer bei „Abbrechen“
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
            afterChange(tree.undo());
        }
    }

    private void redo() {
        if (tree.canRedo()) {
            afterChange(tree.redo());
        }
    }

    /**
     * Nach einer Änderung (auch Rückgängig/Wiederholen): Arbeitskopie schreiben,
     * Liste neu sortieren und die betroffene (sonst die bisher gewählte) Person anzeigen.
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

    /** Nach Änderungen an Medien: Arbeitskopie schreiben, Anzeige aktualisieren. */
    private void afterImageChange() {
        writeWorkingCopy();
        personView.refresh();
        refreshSideWindows();
        updateTitle();
    }

    private void writeWorkingCopy() {
        try {
            file.writeWorkingCopy();
        } catch (IOException e) {
            Dialogs.error(stage, "Arbeitskopie konnte nicht geschrieben werden",
                    "Die Änderung ist im Programm vorhanden, aber nicht in der automatischen Sicherung "
                            + file.getWorkingDirectory() + ".", e);
        }
    }

    /**
     * Titel mit Dateiname und Hinweis auf ungespeicherte Änderungen; aktualisiert außerdem
     * „Speichern“, „Rückgängig“ und „Wiederholen“ im Menü.
     */
    private void updateTitle() {
        String fileName = file.getFile().getFileName().toString();
        stage.setTitle("FamilyTreeViewer - " + fileName + (file.isModified() ? " - UNGESPEICHERT" : ""));
        saveItem.setDisable(!file.isModified());

        undoItem.setDisable(!tree.canUndo());
        undoItem.setText(tree.canUndo() ? "Rückgängig: " + tree.getUndoDescription() : "Rückgängig");
        redoItem.setDisable(!tree.canRedo());
        redoItem.setText(tree.canRedo() ? "Wiederholen: " + tree.getRedoDescription() : "Wiederholen");
    }
}
