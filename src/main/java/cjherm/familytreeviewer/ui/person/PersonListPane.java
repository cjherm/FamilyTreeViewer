package cjherm.familytreeviewer.ui.person;

import cjherm.familytreeviewer.model.FamilyTree;
import cjherm.familytreeviewer.model.Person;
import cjherm.familytreeviewer.texts.Texts;
import cjherm.familytreeviewer.ui.common.Styles;
import cjherm.familytreeviewer.ui.format.PersonFormat;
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
 * Person list ("List" page and selection in the main window): search field, alphabetically
 * sorted person list (persons with a conflict in red) and the number of persons and families.
 */
public final class PersonListPane extends VBox {

    private final FamilyTree tree;
    private final ObservableList<Person> persons = FXCollections.observableArrayList();
    private final FilteredList<Person> filtered = new FilteredList<>(persons);
    private final TextField searchField = new TextField();
    private final ListView<Person> list = new ListView<>(filtered);
    private final Label countLabel = Styles.label("", Styles.SECONDARY);

    private Consumer<Person> onSelect = person -> { };

    public PersonListPane(FamilyTree tree) {
        super(8);
        this.tree = tree;

        searchField.setPromptText(Texts.get("search.prompt"));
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

    /** @param onSelect called with the selected person (or {@code null}) */
    public void setOnSelect(Consumer<Person> onSelect) {
        this.onSelect = onSelect;
    }

    /** Reloads the persons (sorted by surname, given name, year of birth). */
    public void reload() {
        Collator collator = Collator.getInstance(Locale.GERMAN);
        persons.setAll(tree.getPersons().stream()
                .sorted(Comparator.comparing(Person::getSurname, collator)
                        .thenComparing(Person::getGivenName, collator)
                        .thenComparing(p -> p.getBirthYear() == null ? "" : p.getBirthYear()))
                .toList());
        list.refresh();
        countLabel.setText(Texts.get("personList.count", Texts.count("count.persons", tree.getPersons().size()),
                Texts.count("count.families", tree.getFamilies().size())));
    }

    /** All persons in list order (unfiltered). */
    public List<Person> getPersons() {
        return List.copyOf(persons);
    }

    public Person getSelected() {
        return list.getSelectionModel().getSelectedItem();
    }

    /** Selects a person; resets the search if the person is hidden. */
    public void select(Person person) {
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
