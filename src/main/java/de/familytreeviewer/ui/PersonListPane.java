package de.familytreeviewer.ui;

import de.familytreeviewer.model.FamilyTree;
import de.familytreeviewer.model.Person;
import javafx.collections.FXCollections;
import javafx.collections.ObservableList;
import javafx.collections.transformation.FilteredList;
import javafx.geometry.Insets;
import javafx.scene.control.Label;
import javafx.scene.control.ListCell;
import javafx.scene.control.ListView;
import javafx.scene.control.TextField;
import javafx.scene.layout.Priority;
import javafx.scene.layout.VBox;

import java.text.Collator;
import java.util.Comparator;
import java.util.List;
import java.util.Locale;
import java.util.function.Consumer;

/**
 * Inhalt des Fensters „Personen“ ({@link PersonListWindow}): Suchfeld, alphabetisch sortierte Personenliste
 * (Personen mit Konflikt rot) und Anzahl der Personen und Familien.
 */
final class PersonListPane extends VBox {

    private final FamilyTree tree;
    private final ObservableList<Person> persons = FXCollections.observableArrayList();
    private final FilteredList<Person> filtered = new FilteredList<>(persons);
    private final TextField searchField = new TextField();
    private final ListView<Person> list = new ListView<>(filtered);
    private final Label countLabel = Styles.label("", Styles.SECONDARY);

    private Consumer<Person> onSelect = person -> { };

    PersonListPane(FamilyTree tree) {
        super(8);
        this.tree = tree;

        searchField.setPromptText("Person suchen …");
        searchField.textProperty().addListener((obs, old, text) ->
                filtered.setPredicate(p -> PersonFormat.matches(p, text)));

        list.setCellFactory(lv -> new ListCell<>() {
            @Override
            protected void updateItem(Person person, boolean empty) {
                super.updateItem(person, empty);
                setText(empty || person == null ? null : PersonFormat.listEntry(person));
                getStyleClass().remove(Styles.CONFLICT_TEXT);
                if (!empty && person != null && person.hasConflict()) {
                    getStyleClass().add(Styles.CONFLICT_TEXT);
                }
            }
        });
        list.getSelectionModel().selectedItemProperty().addListener((obs, old, person) -> onSelect.accept(person));

        getChildren().addAll(searchField, list, countLabel);
        setPadding(new Insets(8));
        VBox.setVgrow(list, Priority.ALWAYS);
        reload();
    }

    /** @param onSelect wird mit der gewählten Person aufgerufen (oder {@code null}) */
    void setOnSelect(Consumer<Person> onSelect) {
        this.onSelect = onSelect;
    }

    /** Liest die Personen neu ein (sortiert nach Nachname, Vorname, Geburtsjahr). */
    void reload() {
        Collator collator = Collator.getInstance(Locale.GERMAN);
        persons.setAll(tree.getPersons().stream()
                .sorted(Comparator.comparing(Person::getSurname, collator)
                        .thenComparing(Person::getGivenName, collator)
                        .thenComparing(p -> p.getBirthYear() == null ? "" : p.getBirthYear()))
                .toList());
        list.refresh();
        countLabel.setText(Styles.count(tree.getPersons().size(), "Person", "Personen") + ", "
                + Styles.count(tree.getFamilies().size(), "Familie", "Familien"));
    }

    /** Alle Personen in Listenreihenfolge (ungefiltert). */
    List<Person> getPersons() {
        return List.copyOf(persons);
    }

    Person getSelected() {
        return list.getSelectionModel().getSelectedItem();
    }

    /** Wählt eine Person aus; setzt die Suche zurück, falls die Person verborgen ist. */
    void select(Person person) {
        if (!filtered.contains(person)) {
            searchField.clear();
        }
        list.getSelectionModel().select(person);
        list.scrollTo(person);
    }

    void selectFirst() {
        if (!filtered.isEmpty()) {
            list.getSelectionModel().selectFirst();
        }
    }
}
