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
import javafx.scene.Scene;
import javafx.scene.control.CheckMenuItem;
import javafx.scene.control.Menu;
import javafx.scene.control.MenuBar;
import javafx.scene.control.MenuItem;
import javafx.scene.control.SeparatorMenuItem;
import javafx.scene.input.KeyCode;
import javafx.scene.input.KeyCombination;
import javafx.scene.layout.BorderPane;
import javafx.stage.Stage;

import java.io.File;
import java.io.IOException;
import java.util.EnumSet;
import java.util.List;
import java.util.Objects;
import java.util.Optional;
import java.util.Set;
import java.util.function.BiPredicate;
import java.util.function.Consumer;

/**
 * Hauptfenster: Menüleiste, links die Personenliste mit Suche,
 * rechts die Details der gewählten Person.
 * <p>
 * Änderungen landen sofort in der Arbeitskopie der Datei; „Speichern“ überträgt sie ins
 * Original (siehe {@link DocumentSaver}). Vor dem Schließen und vor dem Öffnen einer anderen
 * Datei wird bei ungespeicherten Änderungen nachgefragt.
 */
public class MainWindow {

    private final Stage stage;
    private final ChronikDocument file;
    private final FamilyTree tree;
    private final BiPredicate<File, Stage> onOpenFile;
    private final DocumentSaver saver;
    private final ImageActions images;

    private final PersonListPane personList;
    private final PersonView personView;
    private final PersonListWindow personListWindow;
    private CalendarWindow calendar;
    private FamilyTreeWindow familyTree;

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
        personList.setOnSelect(personView::show);
        this.personListWindow = new PersonListWindow(stage, personList);
    }

    public void show() {
        tree.setMaxUndoSteps(AppSettings.getMaxUndoSteps());
        BorderPane root = new BorderPane(personView);
        root.setTop(createMenuBar());
        updateTitle();
        stage.setScene(new Scene(root, 760, 680));
        stage.setOnCloseRequest(e -> {
            if (!saver.confirmUnsavedChanges()) {
                e.consume();
            }
        });
        stage.setOnHidden(e -> file.close());
        stage.show();
        Platform.runLater(() -> personListWindow.shareAccelerators(stage.getScene())); // Menüleiste erst dann aufgebaut
        if (AppSettings.isPersonListVisible()) {
            personListWindow.show();
        }
        personList.selectFirst();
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
                item("Alle Medien …", null, images::showGallery),
                item("Kalender …", null, this::showCalendar),
                item("Stammbaum …", GermanShortcut.of(KeyCode.T), this::showFamilyTree));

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

    /** Öffnet den Kalender, oder holt ihn nach vorn, wenn er schon offen ist. */
    private void showCalendar() {
        if (calendar == null || !calendar.isShowing()) {
            calendar = new CalendarWindow(stage, personList::getPersons, images, personList::select);
        }
        calendar.show();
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

    /** Aktualisiert die offenen Nebenfenster (Kalender, Stammbaum) nach Änderungen. */
    private void refreshSideWindows() {
        if (calendar != null && calendar.isShowing()) {
            calendar.refresh();
        }
        if (familyTree != null && familyTree.isShowing()) {
            familyTree.refresh();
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
