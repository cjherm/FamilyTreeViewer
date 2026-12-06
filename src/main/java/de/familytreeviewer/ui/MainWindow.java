package de.familytreeviewer.ui;

import de.familytreeviewer.AppSettings;
import de.familytreeviewer.model.Conflict;
import de.familytreeviewer.model.FamilyTree;
import de.familytreeviewer.model.GedcomFile;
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
import javafx.stage.Stage;

import java.io.File;
import java.io.IOException;
import java.text.Collator;
import java.util.Comparator;
import java.util.EnumSet;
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
    private final GedcomFile file;
    private final FamilyTree tree;
    private final BiPredicate<File, Stage> onOpenFile;
    private MenuItem saveItem;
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
    public MainWindow(Stage stage, GedcomFile file, BiPredicate<File, Stage> onOpenFile) {
        this.stage = stage;
        this.file = file;
        this.tree = file.getTree();
        this.onOpenFile = onOpenFile;
    }

    public void show() {
        tree.setMaxUndoSteps(AppSettings.getMaxUndoSteps());
        personView = new PersonView(this::select, this::edit);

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

        MenuItem exitItem = new MenuItem("Beenden");
        exitItem.setOnAction(e -> exit());

        MenuItem settingsItem = new MenuItem("Einstellungen …");
        settingsItem.setOnAction(e -> openSettings());

        Menu chronik = new Menu("Chronik");
        chronik.getItems().addAll(newItem, openItem, saveItem, new SeparatorMenuItem(),
                settingsItem, new SeparatorMenuItem(), exitItem);

        CheckMenuItem personListItem = new CheckMenuItem("Personenliste");
        personListItem.setSelected(true);
        personListItem.setOnAction(e -> setPersonListVisible(personListItem.isSelected()));

        Menu view = new Menu("Ansicht");
        view.getItems().add(personListItem);

        undoItem = new MenuItem("Rückgängig");
        undoItem.setAccelerator(GermanShortcut.of(KeyCode.Z));
        undoItem.setOnAction(e -> undo());

        redoItem = new MenuItem("Wiederholen");
        redoItem.setAccelerator(GermanShortcut.of(KeyCode.Y));
        redoItem.setOnAction(e -> redo());

        Menu editMenu = new Menu("Bearbeiten");
        editMenu.getItems().addAll(undoItem, redoItem);

        return new MenuBar(chronik, editMenu, view);
    }

    private void openFile() {
        File selected = GedFileChooser.showOpenDialog(stage);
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
        try {
            file.save();
            overwriteConfirmed = true;
            updateTitle();
            return true;
        } catch (IOException e) {
            showError("Speichern fehlgeschlagen",
                    "Die Datei " + file.getOriginal() + " konnte nicht gespeichert werden.", e);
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
                "Soll die Datei mit den Änderungen überschrieben werden?\n" + file.getOriginal(),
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

    /** Speichert in eine neue Datei, die ab dann die geöffnete Datei ist. */
    private boolean saveAs() {
        File target = GedFileChooser.showSaveDialog(stage, suggestedNewFile());
        if (target == null) {
            return false;
        }
        try {
            file.saveAs(target.toPath());
        } catch (IOException e) {
            showError("Speichern fehlgeschlagen",
                    "Die Datei " + target + " konnte nicht gespeichert werden.", e);
            return false;
        }
        // Die neue Datei wurde selbst gewählt; weiteres Speichern ohne Rückfrage.
        overwriteConfirmed = true;
        AppSettings.setLastFile(target);
        updateTitle();
        return true;
    }

    /** z. B. „familie-mueller_bearbeitet.ged“ im selben Verzeichnis. */
    private File suggestedNewFile() {
        String name = fileName();
        int dot = name.lastIndexOf('.');
        String base = dot > 0 ? name.substring(0, dot) : name;
        return file.getOriginal().resolveSibling(base + "_bearbeitet.ged").toFile();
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
        new PersonEditDialog(stage, person).showAndWait().ifPresent(data -> {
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
            if (tree.updatePerson(person, data, removeLinks)) {
                afterChange(person);
            }
        });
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
        try {
            file.writeWorkingCopy();
        } catch (IOException e) {
            showError("Arbeitskopie konnte nicht geschrieben werden",
                    "Die Änderung ist im Programm vorhanden, aber nicht in der Arbeitskopie "
                            + file.getWorkingCopy() + ".", e);
        }
        sortPersons();
        personList.refresh();
        select(person);
        personView.show(person);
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
        return file.getOriginal().getFileName().toString();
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
