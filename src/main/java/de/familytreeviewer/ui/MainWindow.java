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
 * Hauptfenster: oben „Chronik“ (Menü), die Personensuche, Rückgängig und Wiederholen, darunter zwei Seiten im A4-Hochformat
 * ({@link PagesPane}), deren Inhalt die Lesezeichen bestimmen (anfangs links der Stammbaum um die
 * gewählte Person, rechts ihre Angaben). Beim Öffnen wird die zuletzt gewählte Person der
 * Chronik gezeigt, sonst eine zufällige.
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
    private final Button undoButton = historyButton(UNDO_ICON);
    private final Button redoButton = historyButton(REDO_ICON);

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
    }

    public void show() {
        tree.setMaxUndoSteps(AppSettings.getMaxUndoSteps());
        leftSide.holder.getChildren().setAll(treeView);
        rightSide.holder.getChildren().setAll(personView);
        undoButton.setOnAction(e -> undo());
        redoButton.setOnAction(e -> redo());
        MenuButton chronik = createChronikMenu();
        PersonSearchField search = new PersonSearchField(personList::getPersons, personList::select);
        HBox toolbar = new HBox(6, chronik, search.withIcon(), undoButton, redoButton);
        toolbar.setAlignment(Pos.CENTER);
        toolbar.setPadding(new Insets(8, 0, 0, 0));
        Styles.style(toolbar, "pages"); // gleicher Hintergrund wie der „Tisch“ unter den Seiten
        PagesPane pages = new PagesPane(leftSide.holder, rightSide.holder,
                createBookmarks(leftSide), createBookmarks(rightSide));
        VBox.setVgrow(pages, Priority.ALWAYS);
        BorderPane root = new BorderPane(new VBox(toolbar, pages));
        updateTitle();
        // Seiten so hoch, wie der Bildschirm es erlaubt (Platz für Titel- und Knopfleiste lassen)
        Rectangle2D screen = Screen.getPrimary().getVisualBounds();
        double[] size = PagesPane.sizeForPageHeight(screen.getHeight() * 0.9 - 100);
        double width = Math.max(MIN_CONTENT_WIDTH, Math.min(size[0], screen.getWidth() * 0.95));
        double height = Math.max(MIN_CONTENT_HEIGHT, size[1] + 45); // + Knopfleiste
        Scene scene = new Scene(root, width, height);
        // Tastenkürzel: ein Aufklappknopf meldet die seiner Einträge nicht selbst an (anders als eine Menüleiste)
        for (MenuItem item : chronik.getItems()) {
            if (item.getAccelerator() != null) {
                scene.getAccelerators().put(item.getAccelerator(), () -> {
                    if (!item.isDisable()) {
                        item.fire();
                    }
                });
            }
        }
        scene.getAccelerators().put(GermanShortcut.of(KeyCode.Z), this::undo);
        scene.getAccelerators().put(GermanShortcut.of(KeyCode.Y), this::redo);
        stage.setScene(scene);
        stage.setOnCloseRequest(e -> {
            if (!saver.confirmUnsavedChanges()) {
                e.consume();
            }
        });
        stage.setOnHidden(e -> file.close());
        stage.show();
        // nicht das Suchfeld vorauswählen (JavaFX fokussiert sonst das erste Eingabefeld), damit sein
        // Hinweistext „Person suchen …“ zu sehen ist
        root.requestFocus();
        // Mindestgröße des Inhalts: 1280 × 960, und die Seiten nicht kleiner als PagesPane.MIN_PAGE_WIDTH
        stage.setMinWidth(stage.getWidth() - stage.getScene().getWidth()
                + Math.max(MIN_CONTENT_WIDTH, root.minWidth(-1)));
        stage.setMinHeight(stage.getHeight() - stage.getScene().getHeight()
                + Math.max(MIN_CONTENT_HEIGHT, root.minHeight(-1)));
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

    /** Knopf „Chronik“ links neben Rückgängig/Wiederholen, mit den Befehlen der früheren Menüleiste. */
    private MenuButton createChronikMenu() {
        MenuItem newItem = item("Neu", GermanShortcut.of(KeyCode.N), () -> { });
        newItem.setDisable(true); // noch nicht implementiert
        saveItem = item("Speichern", GermanShortcut.of(KeyCode.S), saver::save);

        MenuButton chronik = new MenuButton("Chronik");
        chronik.setFocusTraversable(false);
        chronik.getItems().addAll(
                newItem,
                item("Öffnen …", GermanShortcut.of(KeyCode.O), this::openFile),
                saveItem,
                item("Speichern unter …", GermanShortcut.withShift(KeyCode.S), saver::saveAs),
                item("Exportieren …", GermanShortcut.of(KeyCode.E), () -> GedcomExportDialog.show(stage, file)),
                new SeparatorMenuItem(),
                item("Medien hinzufügen …", null, images::addImages),
                new SeparatorMenuItem(),
                item("Einstellungen …", null, this::openSettings),
                new SeparatorMenuItem(),
                item("Beenden", null, this::exit));

        return chronik;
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
     * Aktualisiert die aufgeschlagenen Seiten nach Änderungen (die anderen werden beim
     * Aufschlagen aktualisiert).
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
     * „Speichern“ im Menü sowie die Knöpfe „Rückgängig“ und „Wiederholen“.
     */
    private void updateTitle() {
        String fileName = file.getFile().getFileName().toString();
        stage.setTitle("FamilyTreeViewer - " + fileName + (file.isModified() ? " - UNGESPEICHERT" : ""));
        saveItem.setDisable(!file.isModified());

        undoButton.setDisable(!tree.canUndo());
        undoButton.getTooltip().setText((tree.canUndo() ? "Rückgängig: " + tree.getUndoDescription() : "Rückgängig")
                + " (" + GermanShortcut.of(KeyCode.Z).getDisplayText() + ")");
        redoButton.setDisable(!tree.canRedo());
        redoButton.getTooltip().setText((tree.canRedo() ? "Wiederholen: " + tree.getRedoDescription() : "Wiederholen")
                + " (" + GermanShortcut.of(KeyCode.Y).getDisplayText() + ")");
    }

    /** Gebogener Pfeil nach links (Material Icons „undo“, Apache-Lizenz 2.0). */
    private static final String UNDO_ICON = "M12.5 8c-2.65 0-5.05.99-6.9 2.6L2 7v9h9l-3.62-3.62"
            + "c1.39-1.16 3.16-1.88 5.12-1.88 3.54 0 6.55 2.31 7.6 5.5l2.37-.78C21.08 11.03 17.15 8 12.5 8z";
    /** Gebogener Pfeil nach rechts (Material Icons „redo“, Apache-Lizenz 2.0). */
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
