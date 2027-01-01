package cjherm.familytreeviewer.ui.person;

import cjherm.familytreeviewer.model.FamilyTree;
import cjherm.familytreeviewer.model.Person;
import cjherm.familytreeviewer.texts.Texts;
import cjherm.familytreeviewer.ui.common.BookParts;
import cjherm.familytreeviewer.ui.common.Styles;
import cjherm.familytreeviewer.ui.format.PersonFormat;
import cjherm.familytreeviewer.ui.help.Help;
import javafx.collections.FXCollections;
import javafx.collections.ObservableList;
import javafx.collections.transformation.FilteredList;
import javafx.geometry.Pos;
import javafx.scene.Node;
import javafx.scene.control.Label;
import javafx.scene.control.ListCell;
import javafx.scene.control.ListView;
import javafx.scene.control.TextField;
import javafx.scene.layout.HBox;
import javafx.scene.layout.Priority;
import javafx.scene.layout.Region;
import javafx.scene.layout.VBox;

import java.text.Collator;
import java.text.Normalizer;
import java.util.Comparator;
import java.util.List;
import java.util.Locale;
import java.util.function.Consumer;

/**
 * Person list ("List" page and selection in the main window): search field, alphabetically
 * sorted person list (persons with a conflict in red) and the number of persons and families.
 * <p>
 * Looks like the register of a book: a line with the initial letter before each letter's first person, the
 * surname in bold, the life dates on the right.
 */
public final class PersonListPane extends VBox {

    private final FamilyTree tree;
    private final ObservableList<Person> persons = FXCollections.observableArrayList();
    private final FilteredList<Person> filtered = new FilteredList<>(persons);
    private final TextField searchField = new TextField();
    private final ListView<Person> list = new ListView<>(filtered);
    private final Label countLabel = Styles.label("", "register-count");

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
                setText(null);
                if (empty || person == null) {
                    setGraphic(null);
                    setAccessibleText(null);
                    return;
                }
                Person previous = getIndex() > 0 ? getListView().getItems().get(getIndex() - 1) : null;
                boolean newLetter = previous == null || !letter(previous).equals(letter(person));
                setGraphic(entry(person, newLetter));
                setAccessibleText(PersonFormat.listEntry(person));
            }
        });
        Styles.style(list, "register-list");
        list.getSelectionModel().selectedItemProperty().addListener((obs, old, person) -> onSelect.accept(person));

        Region spacer = new Region();
        HBox.setHgrow(spacer, Priority.ALWAYS);
        Node search = PersonSearchField.withSearchIcon(searchField);
        Styles.style(searchField, "register-search");
        HBox header = new HBox(12, BookParts.pageTitle(Texts.get("personList.title")), spacer, search);
        header.setAlignment(Pos.CENTER_LEFT);
        Styles.style(header, "page-header");
        countLabel.setMaxWidth(Double.MAX_VALUE);
        getChildren().addAll(header, BookParts.ornament(), list, countLabel);
        Styles.style(this, "register");
        Help.on(this, "list-page");
        VBox.setVgrow(list, Priority.ALWAYS);
        reload();
    }

    /** @param onSelect called with the selected person (or {@code null}) */
    public void setOnSelect(Consumer<Person> onSelect) {
        this.onSelect = onSelect;
    }

    /** All persons of a tree, sorted by surname, given name and year of birth. */
    public static List<Person> sorted(FamilyTree tree) {
        Collator collator = Collator.getInstance(Locale.GERMAN);
        return tree.getPersons().stream()
                .sorted(Comparator.comparing(Person::getSurname, collator)
                        .thenComparing(Person::getGivenName, collator)
                        .thenComparing(p -> p.getBirthYear() == null ? "" : p.getBirthYear()))
                .toList();
    }

    /** Reloads the persons (sorted by surname, given name, year of birth). */
    public void reload() {
        persons.setAll(sorted(tree));
        list.refresh();
        // an empty chronicle says so in the middle of the list; a search without results stays empty
        list.setPlaceholder(tree.getPersons().isEmpty() ? Styles.emptyChronicle(Texts.get("emptyChronicle.text")) : null);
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

    /**
     * One row of the register: before the first person of a letter, a line with the letter. Persons without a
     * surname show their full name in its place.
     */
    private static Node entry(Person person, boolean newLetter) {
        String surname = person.getSurname();
        String given = person.getGivenName();
        Label first = Styles.label(surname.isEmpty() ? PersonFormat.fullName(person)
                : given.isEmpty() ? surname : surname + ",", "register-surname");
        first.setMinWidth(Region.USE_PREF_SIZE);
        String rest = surname.isEmpty() ? "" : given;
        if (person.getBirthSurname() != null) {
            rest = Texts.get("person.withBirthName", rest, person.getBirthSurname()).strip();
        }
        Label second = Styles.label(rest, "register-given");
        second.setMinWidth(0);
        Region gap = new Region();
        HBox.setHgrow(gap, Priority.ALWAYS);
        Label years = Styles.label(PersonFormat.lifespan(person), "register-years");
        years.setMinWidth(Region.USE_PREF_SIZE);
        HBox row = new HBox(6, first, second, gap, years);
        row.setAlignment(Pos.BASELINE_LEFT);
        Styles.style(row, "register-row");
        if (person.hasConflict()) {
            Styles.style(row, Styles.CONFLICT_TEXT);
        }
        if (!newLetter) {
            return row;
        }
        Region line = Styles.style(new Region(), "register-letter-line");
        HBox.setHgrow(line, Priority.ALWAYS);
        HBox letter = new HBox(10, Styles.label(letter(person), "register-letter"), line);
        letter.setAlignment(Pos.CENTER_LEFT);
        Styles.style(letter, "register-letter-row");
        return new VBox(letter, row);
    }

    /**
     * Initial letter for grouping: the first letter of the surname without accents (Ü belongs to U, as in the
     * sort order), "–" without a surname.
     */
    static String letter(Person person) {
        String surname = person.getSurname().strip();
        if (surname.isEmpty()) {
            return "–";
        }
        String first = surname.substring(0, surname.offsetByCodePoints(0, 1));
        return Normalizer.normalize(first, Normalizer.Form.NFD).replaceAll("\\p{M}", "").toUpperCase(Texts.locale());
    }

    void selectFirst() {
        if (!filtered.isEmpty()) {
            list.getSelectionModel().selectFirst();
        }
    }
}
