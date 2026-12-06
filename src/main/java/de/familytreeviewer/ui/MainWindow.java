package de.familytreeviewer.ui;

import de.familytreeviewer.model.FamilyTree;
import de.familytreeviewer.model.Person;
import javafx.collections.FXCollections;
import javafx.collections.transformation.FilteredList;
import javafx.geometry.Insets;
import javafx.scene.Scene;
import javafx.scene.control.Label;
import javafx.scene.control.ListCell;
import javafx.scene.control.ListView;
import javafx.scene.control.ScrollPane;
import javafx.scene.control.SplitPane;
import javafx.scene.control.TextField;
import javafx.scene.layout.Priority;
import javafx.scene.layout.VBox;
import javafx.stage.Stage;

import java.io.File;
import java.text.Collator;
import java.util.Comparator;
import java.util.List;
import java.util.Locale;

/**
 * Hauptfenster: links die Personenliste mit Suche, rechts die Details der gewählten Person.
 */
public class MainWindow {

    private final Stage stage;
    private final File gedFile;
    private final FamilyTree tree;

    private ListView<Person> personList;
    private TextField searchField;

    public MainWindow(Stage stage, File gedFile, FamilyTree tree) {
        this.stage = stage;
        this.gedFile = gedFile;
        this.tree = tree;
    }

    public void show() {
        PersonView personView = new PersonView(this::select);

        Collator collator = Collator.getInstance(Locale.GERMAN);
        List<Person> sorted = tree.getPersons().stream()
                .sorted(Comparator.comparing(Person::getSurname, collator)
                        .thenComparing(Person::getGivenName, collator)
                        .thenComparing(p -> p.getBirthYear() == null ? "" : p.getBirthYear()))
                .toList();
        FilteredList<Person> filtered = new FilteredList<>(FXCollections.observableArrayList(sorted));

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

        VBox left = new VBox(8, searchField, personList, count);
        left.setPadding(new Insets(8));
        VBox.setVgrow(personList, Priority.ALWAYS);

        ScrollPane right = new ScrollPane(personView);
        right.setFitToWidth(true);

        SplitPane split = new SplitPane(left, right);
        split.setDividerPositions(0.3);
        SplitPane.setResizableWithParent(left, false);

        stage.setTitle("FamilyTreeViewer - " + gedFile.getName());
        stage.setScene(new Scene(split, 1000, 680));
        stage.show();

        if (!filtered.isEmpty()) {
            personList.getSelectionModel().selectFirst();
        }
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
