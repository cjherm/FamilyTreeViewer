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

    /**
     * Was eine Seite zeigt; gewählt über die Lesezeichen an ihrer Außenkante, in dieser
     * Reihenfolge von oben nach unten (Wunsch des Nutzers).
     */
    private enum Page {
        PERSON("Person"), LIST("Liste"), MEDIA("Medien"), TREE("Stammbaum"), CALENDAR("Kalender"), MAP("Karte");

        private final String title;

        Page(String title) {
            this.title = title;
        }
    }

    /** Eine der beiden Buchseiten mit ihren Lesezeichen. */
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
    // erst beim ersten Aufschlagen erzeugt (die Karte lädt erst dann etwas aus dem Internet)
    private MapPane mapPane;
    private CalendarView calendarView;
    private GalleryView galleryView;
    /** Personenliste der Seite „Liste“ (eigene Instanz neben der im Personenfenster). */
    private PersonListPane listPage;
    private boolean syncingListPage;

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
            // die Karte möglichst auf der anderen Seite aufschlagen, damit die Person sichtbar bleibt
            if (sideShowing(Page.MAP) == null) {
                showPage(leftSide.page == Page.PERSON ? rightSide : leftSide, Page.MAP);
            }
            mapPane.showPlace(personList.getSelected(), what, event);
        });
        this.treeView = new FamilyTreeView(tree, images, personList::select, true);
        personList.setOnSelect(this::showPerson);
        this.personListWindow = new PersonListWindow(stage, personList);
    }

    public void show() {
        tree.setMaxUndoSteps(AppSettings.getMaxUndoSteps());
        leftSide.holder.getChildren().setAll(treeView);
        rightSide.holder.getChildren().setAll(personView);
        BorderPane root = new BorderPane(new PagesPane(leftSide.holder, rightSide.holder,
                createBookmarks(leftSide), createBookmarks(rightSide)));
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

    /** Zeigt die Person (Personenansicht, Mitte des Stammbaums, Karte, Liste). */
    private void showPerson(Person person) {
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
                item("Person", null, () -> showPage(rightSide, Page.PERSON)),
                item("Liste", null, () -> showPage(rightSide, Page.LIST)),
                item("Alle Medien", null, () -> showPage(rightSide, Page.MEDIA)),
                item("Stammbaum", null, () -> showPage(leftSide, Page.TREE)),
                item("Kalender", null, () -> showPage(rightSide, Page.CALENDAR)),
                item("Karte", GermanShortcut.of(KeyCode.K), () -> showPage(rightSide, Page.MAP)),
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

    // --- Buchseiten: Person, Liste, Medien, Stammbaum, Kalender, Karte ------------

    /**
     * Lesezeichen wie bei einem Buch, um 90° gedreht an der Außenkante der Seite: rechts
     * Schrift von oben nach unten, links von unten nach oben.
     */
    private Node createBookmarks(Side side) {
        ToggleGroup group = new ToggleGroup();
        VBox box = new VBox(4);
        for (Page p : Page.values()) {
            ToggleButton button = new ToggleButton(p.title);
            button.setToggleGroup(group);
            button.setFocusTraversable(false);
            button.setRotate(side.left ? -90 : 90); // die abgerundete Kante zeigt nach außen
            Styles.style(button, "bookmark");
            // das gewählte Lesezeichen bleibt gewählt (kein „Abwählen“ per Klick)
            button.addEventFilter(MouseEvent.MOUSE_PRESSED, e -> {
                if (button.isSelected()) {
                    e.consume();
                }
            });
            button.setOnAction(e -> showPage(side, p));
            side.bookmarks.put(p, button);
            box.getChildren().add(new Group(button)); // Group: die Drehung zählt für das Layout
        }
        side.bookmarks.get(side.page).setSelected(true);
        return box;
    }

    /** Die Seite, die gerade {@code page} zeigt, oder {@code null}. */
    private Side sideShowing(Page page) {
        return leftSide.page == page ? leftSide : rightSide.page == page ? rightSide : null;
    }

    /**
     * Schlägt eine Seite auf. Zeigt die andere Seite schon diesen Inhalt, tauschen die beiden
     * Seiten ihren Inhalt (jeder Inhalt kann nur auf einer Seite stehen).
     */
    private void showPage(Side side, Page newPage) {
        if (side.page == newPage) {
            side.bookmarks.get(newPage).setSelected(true);
            return;
        }
        Side other = side == leftSide ? rightSide : leftSide;
        Page previous = side.page;
        side.page = newPage;
        if (other.page == newPage) {
            other.page = previous;
            other.holder.getChildren().clear(); // erst freigeben, dann auf der anderen Seite einsetzen
            side.holder.getChildren().setAll(content(newPage));
            other.holder.getChildren().setAll(content(previous));
            other.bookmarks.get(previous).setSelected(true);
        } else {
            side.holder.getChildren().setAll(content(newPage));
        }
        side.bookmarks.get(newPage).setSelected(true);
    }

    /** Inhalt einer Seite, auf den aktuellen Stand gebracht (beim ersten Mal erzeugt). */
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
                    // Auswahl wählt die Person (z. B. im Stammbaum); die Liste bleibt aufgeschlagen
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

    /** Markiert in der Seite „Liste“ die gewählte Person, ohne die Auswahl erneut zu melden. */
    private void syncListPage(Person person) {
        if (listPage != null && person != null && listPage.getSelected() != person) {
            syncingListPage = true;
            listPage.select(person);
            syncingListPage = false;
        }
    }

    /**
     * Aus Kalender oder Medien zu einer Person springen: ist „Person“ nirgends aufgeschlagen,
     * wird sie auf der Seite von Kalender bzw. Medien aufgeschlagen.
     */
    private void jumpToPerson(Page from, Person person) {
        Side side = sideShowing(from);
        if (sideShowing(Page.PERSON) == null && side != null) {
            showPage(side, Page.PERSON);
        }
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
     * Aktualisiert das Stammbaumfenster und die aufgeschlagenen Seiten nach Änderungen (die
     * anderen werden beim Aufschlagen aktualisiert).
     */
    private void refreshSideWindows() {
        if (familyTree != null && familyTree.isShowing()) {
            familyTree.refresh();
        }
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
