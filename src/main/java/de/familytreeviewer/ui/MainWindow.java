package de.familytreeviewer.ui;

import de.familytreeviewer.AppSettings;
import de.familytreeviewer.model.ChronikImage;
import de.familytreeviewer.model.Conflict;
import de.familytreeviewer.model.ImageTag;
import de.familytreeviewer.model.PersonData;
import de.familytreeviewer.model.FamilyTree;
import de.familytreeviewer.model.ChronikDocument;
import de.familytreeviewer.model.Person;
import javafx.application.Platform;
import javafx.collections.FXCollections;
import javafx.collections.ObservableList;
import javafx.collections.transformation.FilteredList;
import javafx.geometry.Insets;
import javafx.scene.Scene;
import javafx.scene.control.Alert;
import javafx.scene.control.ButtonBar;
import javafx.scene.control.ButtonType;
import javafx.scene.control.CheckMenuItem;
import javafx.scene.control.Label;
import javafx.scene.control.ListCell;
import javafx.scene.control.ListView;
import javafx.scene.control.Menu;
import javafx.scene.control.MenuBar;
import javafx.scene.control.MenuItem;
import javafx.scene.control.SeparatorMenuItem;
import javafx.scene.control.SplitPane;
import javafx.scene.control.TextField;
import javafx.scene.input.KeyCode;
import javafx.scene.layout.BorderPane;
import javafx.scene.layout.Priority;
import javafx.scene.layout.VBox;
import javafx.scene.image.Image;
import javafx.stage.Stage;
import javafx.stage.Window;

import java.io.File;
import java.io.IOException;
import java.text.Collator;
import java.util.Comparator;
import java.util.ArrayList;
import java.util.EnumSet;
import java.util.List;
import java.util.Locale;
import java.util.Optional;
import java.util.Set;
import java.util.function.BiPredicate;

/**
 * Hauptfenster: Menüleiste, links die Personenliste mit Suche,
 * rechts die Details der gewählten Person.
 * <p>
 * Änderungen landen sofort in der Arbeitskopie der Datei; „Speichern“ überträgt sie ins
 * Original. Vor dem Schließen und vor dem Öffnen einer anderen Datei wird bei
 * ungespeicherten Änderungen nachgefragt.
 */
public class MainWindow {

    private final Stage stage;
    private final ChronikDocument file;
    private final FamilyTree tree;
    private final BiPredicate<File, Stage> onOpenFile;
    private MenuItem saveItem;
    private ImageCache imageCache;
    private MenuItem undoItem;
    private MenuItem redoItem;
    /** Ob das Überschreiben der Datei in dieser Sitzung schon bestätigt wurde. */
    private boolean overwriteConfirmed;

    private final ObservableList<Person> persons = FXCollections.observableArrayList();
    private ListView<Person> personList;
    private TextField searchField;
    private PersonView personView;
    private SplitPane split;
    private VBox personListPane;
    private double dividerPosition = 0.3;

    /**
     * @param onOpenFile öffnet eine weitere .ged-Datei (zweites Argument: dieses Fenster
     *                   als Besitzer für Fehlermeldungen); liefert {@code true} bei Erfolg,
     *                   dann schließt sich dieses Fenster
     */
    public MainWindow(Stage stage, ChronikDocument file, BiPredicate<File, Stage> onOpenFile) {
        this.stage = stage;
        this.file = file;
        this.tree = file.getTree();
        this.onOpenFile = onOpenFile;
    }

    public void show() {
        tree.setMaxUndoSteps(AppSettings.getMaxUndoSteps());
        imageCache = new ImageCache(file);
        personView = new PersonView(this::select, this::edit, new PersonView.ImageSupport() {
            @Override
            public List<ChronikImage> imagesOf(Person person) {
                return tree.getChronikData().getImagesOf(person.getId());
            }

            @Override
            public Image thumbnail(ChronikImage image, double height) {
                return imageCache.thumbnail(image, height);
            }

            @Override
            public void open(List<ChronikImage> images, int index) {
                jumpTo(openImages(stage, images, index));
            }
        });

        sortPersons();
        FilteredList<Person> filtered = new FilteredList<>(persons);

        searchField = new TextField();
        searchField.setPromptText("Person suchen …");
        searchField.textProperty().addListener((obs, old, text) -> {
            String query = text.trim().toLowerCase(Locale.ROOT);
            filtered.setPredicate(p -> query.isEmpty()
                    || PersonFormat.listEntry(p).toLowerCase(Locale.ROOT).contains(query)
                    || p.getFullName().toLowerCase(Locale.ROOT).contains(query));
        });

        personList = new ListView<>(filtered);
        personList.setCellFactory(lv -> new ListCell<>() {
            @Override
            protected void updateItem(Person person, boolean empty) {
                super.updateItem(person, empty);
                setText(empty || person == null ? null : PersonFormat.listEntry(person));
                // Personen mit Konflikt in der Liste rot hervorheben
                setStyle(!empty && person != null && person.hasConflict() ? "-fx-text-fill: #c62828;" : "");
            }
        });
        personList.getSelectionModel().selectedItemProperty()
                .addListener((obs, old, person) -> personView.show(person));

        Label count = new Label(count(tree.getPersons().size(), "Person", "Personen") + ", "
                + count(tree.getFamilies().size(), "Familie", "Familien"));
        count.setStyle("-fx-text-fill: #666;");

        personListPane = new VBox(8, searchField, personList, count);
        personListPane.setPadding(new Insets(8));
        VBox.setVgrow(personList, Priority.ALWAYS);

        split = new SplitPane(personListPane, personView);
        split.setDividerPositions(dividerPosition);
        SplitPane.setResizableWithParent(personListPane, false);

        BorderPane root = new BorderPane(split);
        root.setTop(createMenuBar());
        updateTitle();
        stage.setScene(new Scene(root, 1000, 680));
        stage.setOnCloseRequest(e -> {
            if (!confirmUnsavedChanges()) {
                e.consume();
            }
        });
        stage.setOnHidden(e -> file.close());
        stage.show();

        if (!filtered.isEmpty()) {
            personList.getSelectionModel().selectFirst();
        }
    }

    private MenuBar createMenuBar() {
        MenuItem newItem = new MenuItem("Neu");
        newItem.setAccelerator(GermanShortcut.of(KeyCode.N));
        newItem.setDisable(true); // noch nicht implementiert

        MenuItem openItem = new MenuItem("Öffnen …");
        openItem.setAccelerator(GermanShortcut.of(KeyCode.O));
        openItem.setOnAction(e -> openFile());

        saveItem = new MenuItem("Speichern");
        saveItem.setAccelerator(GermanShortcut.of(KeyCode.S));
        saveItem.setOnAction(e -> save());

        MenuItem saveAsItem = new MenuItem("Speichern unter …");
        saveAsItem.setAccelerator(GermanShortcut.withShift(KeyCode.S));
        saveAsItem.setOnAction(e -> saveAs());

        MenuItem exitItem = new MenuItem("Beenden");
        exitItem.setOnAction(e -> exit());

        MenuItem settingsItem = new MenuItem("Einstellungen …");
        settingsItem.setOnAction(e -> openSettings());

        Menu chronik = new Menu("Chronik");
        chronik.getItems().addAll(newItem, openItem, saveItem, saveAsItem, new SeparatorMenuItem(),
                settingsItem, new SeparatorMenuItem(), exitItem);

        CheckMenuItem personListItem = new CheckMenuItem("Personenliste");
        personListItem.setSelected(true);
        personListItem.setOnAction(e -> setPersonListVisible(personListItem.isSelected()));

        Menu view = new Menu("Ansicht");
        MenuItem galleryItem = new MenuItem("Alle Bilder …");
        galleryItem.setOnAction(e -> jumpTo(new ImageGalleryWindow(stage, tree, imageCache,
                (images, index) -> openImages(stage, images, index), this::addImages).showAndWait()));
        view.getItems().addAll(personListItem, new SeparatorMenuItem(), galleryItem);

        undoItem = new MenuItem("Rückgängig");
        undoItem.setAccelerator(GermanShortcut.of(KeyCode.Z));
        undoItem.setOnAction(e -> undo());

        redoItem = new MenuItem("Wiederholen");
        redoItem.setAccelerator(GermanShortcut.of(KeyCode.Y));
        redoItem.setOnAction(e -> redo());

        MenuItem addImagesItem = new MenuItem("Bild/er hinzufügen …");
        addImagesItem.setOnAction(e -> jumpTo(addImages(stage)));

        Menu editMenu = new Menu("Bearbeiten");
        editMenu.getItems().addAll(undoItem, redoItem, new SeparatorMenuItem(), addImagesItem);

        return new MenuBar(chronik, editMenu, view);
    }

    private void openFile() {
        File selected = ChronikFileChooser.showOpenDialog(stage);
        if (selected != null && confirmUnsavedChanges() && onOpenFile.test(selected, stage)) {
            stage.close();
        }
    }

    private void exit() {
        if (confirmUnsavedChanges()) {
            file.close();
            Platform.exit();
        }
    }

    /** @return {@code true}, wenn erfolgreich gespeichert wurde */
    private boolean save() {
        if (!overwriteConfirmed) {
            Boolean overwrite = askOverwrite();
            if (overwrite == null) {
                return false;
            }
            if (!overwrite) {
                return saveAs();
            }
        }
        if (file.getFormat() == ChronikDocument.Format.GEDCOM && file.hasChronikContent()) {
            GedcomChoice choice = confirmGedcomLoss();
            if (choice == GedcomChoice.CHRONIK) {
                return saveAs();
            }
            if (choice == GedcomChoice.CANCEL) {
                return false;
            }
        }
        try {
            file.save();
            overwriteConfirmed = true;
            updateTitle();
            return true;
        } catch (IOException e) {
            showError("Speichern fehlgeschlagen",
                    "Die Datei " + file.getFile() + " konnte nicht gespeichert werden.", e);
            return false;
        }
    }

    /**
     * Fragt beim ersten Speichern, ob die geöffnete Datei überschrieben werden soll.
     *
     * @return {@code true} = überschreiben, {@code false} = als neue Datei speichern,
     * {@code null} = abbrechen
     */
    private Boolean askOverwrite() {
        ButtonType overwriteButton = new ButtonType("Überschreiben", ButtonBar.ButtonData.YES);
        ButtonType newFileButton = new ButtonType("Als neue Datei speichern …", ButtonBar.ButtonData.NO);
        ButtonType cancelButton = new ButtonType("Abbrechen", ButtonBar.ButtonData.CANCEL_CLOSE);

        Alert alert = new Alert(Alert.AlertType.CONFIRMATION,
                "Soll die Datei mit den Änderungen überschrieben werden?\n" + file.getFile(),
                overwriteButton, newFileButton, cancelButton);
        alert.initOwner(stage);
        alert.setTitle("Datei überschreiben?");
        alert.setHeaderText(fileName() + " überschreiben?");

        ButtonType result = alert.showAndWait().orElse(cancelButton);
        if (result == overwriteButton) {
            return true;
        }
        return result == newFileButton ? Boolean.FALSE : null;
    }

    /**
     * Speichert in eine neue Datei (Chronik oder GEDCOM), die ab dann die geöffnete Datei ist.
     * Vorgeschlagen wird immer eine Chronik.
     */
    private boolean saveAs() {
        ChronikFileChooser.Target target =
                ChronikFileChooser.showSaveDialog(stage, suggestedNewFile(), ChronikDocument.Format.CHRONIK);
        if (target == null) {
            return false;
        }
        if (target.format() == ChronikDocument.Format.GEDCOM && file.hasChronikContent()) {
            GedcomChoice choice = confirmGedcomLoss();
            if (choice == GedcomChoice.CHRONIK) {
                return saveAs();
            }
            if (choice == GedcomChoice.CANCEL) {
                return false;
            }
        }
        try {
            file.saveAs(target.file().toPath(), target.format());
        } catch (IOException e) {
            showError("Speichern fehlgeschlagen",
                    "Die Datei " + target.file() + " konnte nicht gespeichert werden.", e);
            return false;
        }
        // Die neue Datei wurde selbst gewählt; weiteres Speichern ohne Rückfrage.
        overwriteConfirmed = true;
        AppSettings.setLastFile(target.file());
        updateTitle();
        return true;
    }

    private enum GedcomChoice { GEDCOM, CHRONIK, CANCEL }

    /** Warnt, dass beim Speichern als GEDCOM die Zusatzangaben der Chronik verloren gehen. */
    private GedcomChoice confirmGedcomLoss() {
        ButtonType gedcomButton = new ButtonType("Trotzdem als GEDCOM speichern", ButtonBar.ButtonData.LEFT);
        ButtonType chronikButton = new ButtonType("Als Chronik speichern …", ButtonBar.ButtonData.YES);
        ButtonType cancelButton = new ButtonType("Abbrechen", ButtonBar.ButtonData.CANCEL_CLOSE);

        int imageCount = file.getData().getImages().size();
        String images = imageCount == 0 ? "" : imageCount == 1
                ? " (diese Chronik enthält 1 Bild)" : " (diese Chronik enthält " + imageCount + " Bilder)";
        Alert alert = new Alert(Alert.AlertType.WARNING,
                "Eine GEDCOM-Datei enthält nur den Stammbaum. Zusätzliche Informationen der "
                        + "Chronik, z. B. Bilder und Markierungen" + images + ", gehen dabei verloren.\n\n"
                        + "Um alles zu behalten, als Chronik (*.chronik) speichern.",
                gedcomButton, chronikButton, cancelButton);
        alert.initOwner(stage);
        alert.setTitle("Zusätzliche Informationen gehen verloren");
        alert.setHeaderText("Als GEDCOM speichern?");
        ButtonType result = alert.showAndWait().orElse(cancelButton);
        if (result == gedcomButton) {
            return GedcomChoice.GEDCOM;
        }
        return result == chronikButton ? GedcomChoice.CHRONIK : GedcomChoice.CANCEL;
    }

    /**
     * Vorschlag für „Speichern unter“: bei einer GEDCOM-Datei gleicher Name als Chronik,
     * bei einer Chronik „…_bearbeitet.chronik“, jeweils im selben Verzeichnis.
     */
    private File suggestedNewFile() {
        String name = fileName();
        int dot = name.lastIndexOf('.');
        String base = dot > 0 ? name.substring(0, dot) : name;
        String suffix = file.getFormat() == ChronikDocument.Format.CHRONIK ? "_bearbeitet" : "";
        return file.getFile().resolveSibling(base + suffix + ChronikDocument.CHRONIK_EXTENSION).toFile();
    }

    /**
     * Fragt bei ungespeicherten Änderungen, ob gespeichert werden soll.
     *
     * @return {@code true}, wenn fortgefahren werden darf (gespeichert oder verworfen),
     * {@code false} bei „Abbrechen“ oder wenn das Speichern fehlschlug
     */
    private boolean confirmUnsavedChanges() {
        if (!file.isModified()) {
            return true;
        }
        ButtonType saveButton = new ButtonType("Speichern", ButtonBar.ButtonData.YES);
        ButtonType discardButton = new ButtonType("Nicht speichern", ButtonBar.ButtonData.NO);
        ButtonType cancelButton = new ButtonType("Abbrechen", ButtonBar.ButtonData.CANCEL_CLOSE);

        Alert alert = new Alert(Alert.AlertType.WARNING,
                "Es gibt ungespeicherte Änderungen. Sollen sie gespeichert werden?",
                saveButton, discardButton, cancelButton);
        alert.initOwner(stage);
        alert.setTitle("Ungespeicherte Änderungen");
        alert.setHeaderText(fileName());

        ButtonType result = alert.showAndWait().orElse(cancelButton);
        if (result == saveButton) {
            return save();
        }
        return result == discardButton;
    }

    private void setPersonListVisible(boolean visible) {
        boolean shown = split.getItems().contains(personListPane);
        if (visible && !shown) {
            split.getItems().add(0, personListPane);
            split.setDividerPositions(dividerPosition);
        } else if (!visible && shown) {
            dividerPosition = split.getDividerPositions()[0];
            split.getItems().remove(personListPane);
        }
    }

    private void edit(Person person) {
        int imageCount = tree.getChronikData().getImagesOf(person.getId()).size();
        new PersonEditDialog(stage, person, imageCount).showAndWait().ifPresent(result -> {
            PersonData data = result.data();
            Set<Conflict.Type> removeLinks = EnumSet.noneOf(Conflict.Type.class);
            for (Conflict conflict : tree.findNewConflicts(person, data)) {
                Optional<Conflict.Resolution> resolution = ConflictDialog.ask(stage, conflict);
                if (resolution.isEmpty()) {
                    return; // Abbrechen: gar nichts ändern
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
            List<ChronikImage> imported = importImages(result.newImages());
            if (imported == null) {
                return; // Fehler beim Kopieren der Bilder: nichts ändern
            }
            // Neue Bilder sofort mit der Person verknüpfen (Stelle wird danach markiert)
            List<ChronikImage> linked = imported.stream()
                    .map(i -> i.withTag(ImageTag.withoutPosition(person.getId()))).toList();
            if (tree.updatePerson(person, data, removeLinks,
                    linked.isEmpty() ? null : d -> linked.forEach(d::addImage))) {
                afterChange(person);
            }
            if (!linked.isEmpty()) {
                jumpTo(openImages(stage, linked, 0));
            }
        });
    }

    // --- Bilder ----------------------------------------------------------------

    /**
     * Kopiert die Dateien in die Chronik.
     *
     * @return die neuen Bilder (ohne Markierungen), oder {@code null} bei einem Fehler
     */
    private List<ChronikImage> importImages(List<File> files) {
        List<ChronikImage> imported = new ArrayList<>();
        for (File f : files) {
            try {
                imported.add(file.importImage(f.toPath()));
            } catch (IOException e) {
                showError("Bild konnte nicht hinzugefügt werden", f.getAbsolutePath(), e);
                return null;
            }
        }
        return imported;
    }

    /**
     * Fügt Bilder ohne Personenbezug zur Chronik hinzu und öffnet sie danach zum Markieren.
     *
     * @return Person, zu der gesprungen werden soll, oder {@code null}
     */
    private Person addImages(Window owner) {
        List<ChronikImage> imported = importImages(ChronikFileChooser.showImagesDialog(owner));
        if (imported == null || imported.isEmpty()) {
            return null;
        }
        String description = imported.size() == 1 ? "Bild hinzufügen" : imported.size() + " Bilder hinzufügen";
        tree.editImages(description, d -> imported.forEach(d::addImage));
        afterImageChange();
        return openImages(owner, imported, 0);
    }

    /**
     * Öffnet Bilder zum Ansehen und Markieren (wartet, bis das Fenster geschlossen ist).
     *
     * @return Person, zu der gesprungen werden soll, oder {@code null}
     */
    private Person openImages(Window owner, List<ChronikImage> images, int index) {
        return new ImageTagWindow(owner, tree, imageCache, images, index,
                () -> List.copyOf(persons), this::afterImageChange).showAndWait();
    }

    /** Nach Änderungen an Bildern: Arbeitskopie schreiben, Anzeige aktualisieren. */
    private void afterImageChange() {
        writeWorkingCopy();
        personView.refresh();
        updateTitle();
    }

    private void jumpTo(Person person) {
        if (person != null) {
            select(person);
        }
    }

    private void writeWorkingCopy() {
        try {
            file.writeWorkingCopy();
        } catch (IOException e) {
            showError("Arbeitskopie konnte nicht geschrieben werden",
                    "Die Änderung ist im Programm vorhanden, aber nicht in der Arbeitskopie "
                            + file.getWorkingCopy() + ".", e);
        }
    }

    private void openSettings() {
        if (new SettingsDialog(stage).showAndWait().orElse(false)) {
            tree.setMaxUndoSteps(AppSettings.getMaxUndoSteps());
            updateTitle();
        }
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
     * Liste neu sortieren und die betroffene Person anzeigen.
     */
    private void afterChange(Person person) {
        writeWorkingCopy();
        Person shown = person != null ? person : personList.getSelectionModel().getSelectedItem();
        sortPersons();
        personList.refresh();
        if (shown != null) {
            select(shown);
            personView.show(shown);
        } else {
            personView.refresh();
        }
        updateTitle();
    }

    /** Sortiert die Personenliste nach Nachname, Vorname und Geburtsjahr. */
    private void sortPersons() {
        Collator collator = Collator.getInstance(Locale.GERMAN);
        persons.setAll(tree.getPersons().stream()
                .sorted(Comparator.comparing(Person::getSurname, collator)
                        .thenComparing(Person::getGivenName, collator)
                        .thenComparing(p -> p.getBirthYear() == null ? "" : p.getBirthYear()))
                .toList());
    }

    /**
     * Titel mit Dateiname und Hinweis auf ungespeicherte Änderungen; aktualisiert außerdem
     * „Speichern“, „Rückgängig“ und „Wiederholen“ im Menü.
     */
    private void updateTitle() {
        stage.setTitle("FamilyTreeViewer - " + fileName() + (file.isModified() ? " - UNGESPEICHERT" : ""));
        saveItem.setDisable(!file.isModified());

        undoItem.setDisable(!tree.canUndo());
        undoItem.setText(tree.canUndo() ? "Rückgängig: " + tree.getUndoDescription() : "Rückgängig");
        redoItem.setDisable(!tree.canRedo());
        redoItem.setText(tree.canRedo() ? "Wiederholen: " + tree.getRedoDescription() : "Wiederholen");
    }

    private String fileName() {
        return file.getFile().getFileName().toString();
    }

    private void showError(String title, String message, Exception e) {
        Alert alert = new Alert(Alert.AlertType.ERROR);
        alert.initOwner(stage);
        alert.setTitle(title);
        alert.setHeaderText(message);
        alert.setContentText(ErrorText.of(e));
        alert.showAndWait();
    }

    private static String count(int n, String singular, String plural) {
        return n + " " + (n == 1 ? singular : plural);
    }

    /** Wählt eine Person in der Liste aus (setzt die Suche zurück, falls sie verborgen ist). */
    private void select(Person person) {
        if (!personList.getItems().contains(person)) {
            searchField.clear();
        }
        personList.getSelectionModel().select(person);
        personList.scrollTo(person);
    }
}
