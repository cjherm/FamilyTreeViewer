package de.familytreeviewer.ui;

import de.familytreeviewer.model.FamilyTree;
import de.familytreeviewer.model.Person;
import javafx.application.Platform;
import javafx.collections.FXCollections;
import javafx.collections.ObservableList;
import javafx.collections.transformation.FilteredList;
import javafx.geometry.Insets;
import javafx.scene.Scene;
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
import javafx.scene.input.KeyCombination;
import javafx.scene.layout.BorderPane;
import javafx.scene.layout.Priority;
import javafx.scene.layout.VBox;
import javafx.stage.Stage;

import java.io.File;
import java.text.Collator;
import java.util.Comparator;
import java.util.Locale;
import java.util.function.BiPredicate;

/**
 * Hauptfenster: Menüleiste, links die Personenliste mit Suche,
 * rechts die Details der gewählten Person.
 */
public class MainWindow {

    private final Stage stage;
    private final File gedFile;
    private final FamilyTree tree;
    private final BiPredicate<File, Stage> onOpenFile;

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
    public MainWindow(Stage stage, File gedFile, FamilyTree tree, BiPredicate<File, Stage> onOpenFile) {
        this.stage = stage;
        this.gedFile = gedFile;
        this.tree = tree;
        this.onOpenFile = onOpenFile;
    }

    public void show() {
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
            }
        });
        personList.getSelectionModel().selectedItemProperty()
                .addListener((obs, old, person) -> personView.show(person));

        Label count = new Label(tree.getPersons().size() + " Personen, " + tree.getFamilies().size() + " Familien");
        count.setStyle("-fx-text-fill: #666;");

        personListPane = new VBox(8, searchField, personList, count);
        personListPane.setPadding(new Insets(8));
        VBox.setVgrow(personList, Priority.ALWAYS);

        split = new SplitPane(personListPane, personView);
        split.setDividerPositions(dividerPosition);
        SplitPane.setResizableWithParent(personListPane, false);

        updateTitle();
        BorderPane root = new BorderPane(split);
        root.setTop(createMenuBar());
        stage.setScene(new Scene(root, 1000, 680));
        stage.show();

        if (!filtered.isEmpty()) {
            personList.getSelectionModel().selectFirst();
        }
    }

    private MenuBar createMenuBar() {
        MenuItem newItem = new MenuItem("Neu");
        newItem.setAccelerator(KeyCombination.keyCombination("Shortcut+N"));
        newItem.setDisable(true); // noch nicht implementiert

        MenuItem openItem = new MenuItem("Öffnen …");
        openItem.setAccelerator(KeyCombination.keyCombination("Shortcut+O"));
        openItem.setOnAction(e -> openFile());

        MenuItem saveItem = new MenuItem("Speichern");
        saveItem.setAccelerator(KeyCombination.keyCombination("Shortcut+S"));
        saveItem.setDisable(true); // noch nicht implementiert

        MenuItem exitItem = new MenuItem("Beenden");
        exitItem.setOnAction(e -> Platform.exit());

        Menu chronik = new Menu("Chronik");
        chronik.getItems().addAll(newItem, openItem, saveItem, new SeparatorMenuItem(), exitItem);

        CheckMenuItem personListItem = new CheckMenuItem("Personenliste");
        personListItem.setSelected(true);
        personListItem.setOnAction(e -> setPersonListVisible(personListItem.isSelected()));

        Menu options = new Menu("Options");
        options.getItems().add(personListItem);

        return new MenuBar(chronik, options);
    }

    private void openFile() {
        File file = GedFileChooser.showOpenDialog(stage);
        if (file != null && onOpenFile.test(file, stage)) {
            stage.close();
        }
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
            tree.updatePerson(person, data);
            sortPersons();
            personList.refresh();
            select(person);
            personView.show(person);
            updateTitle();
        });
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

    /** Titel mit Dateiname; ein „*“ zeigt ungespeicherte Änderungen an. */
    private void updateTitle() {
        stage.setTitle("FamilyTreeViewer - " + (tree.isModified() ? "*" : "") + gedFile.getName());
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
