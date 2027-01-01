package cjherm.familytreeviewer.ui.person;

import cjherm.familytreeviewer.model.ImportComparison;
import cjherm.familytreeviewer.model.Person;
import cjherm.familytreeviewer.model.Relatives;
import cjherm.familytreeviewer.texts.Texts;
import cjherm.familytreeviewer.ui.common.Dialogs;
import cjherm.familytreeviewer.ui.common.Styles;
import cjherm.familytreeviewer.ui.format.PersonFormat;
import cjherm.familytreeviewer.ui.help.Help;
import javafx.application.Platform;
import javafx.beans.property.BooleanProperty;
import javafx.beans.property.SimpleBooleanProperty;
import javafx.collections.FXCollections;
import javafx.collections.transformation.FilteredList;
import javafx.css.PseudoClass;
import javafx.geometry.Insets;
import javafx.geometry.Pos;
import javafx.scene.Node;
import javafx.scene.control.Button;
import javafx.scene.control.ButtonBar;
import javafx.scene.control.ButtonType;
import javafx.scene.control.Dialog;
import javafx.scene.control.Label;
import javafx.scene.control.ListView;
import javafx.scene.control.MenuButton;
import javafx.scene.control.MenuItem;
import javafx.scene.control.TextField;
import javafx.scene.control.Tooltip;
import javafx.scene.control.cell.CheckBoxListCell;
import javafx.scene.layout.HBox;
import javafx.scene.layout.Priority;
import javafx.scene.layout.StackPane;
import javafx.scene.layout.VBox;
import javafx.stage.Window;
import javafx.util.StringConverter;

import java.util.Collection;
import java.util.HashSet;
import java.util.LinkedHashMap;
import java.util.List;
import java.util.Map;
import java.util.Set;
import java.util.concurrent.atomic.AtomicBoolean;
import java.util.function.Function;
import java.util.stream.Collectors;

/**
 * Choice of persons with check boxes and a search field: for the calendar, or what to import from another chronicle
 * (then also with whole groups of relatives and a line that says what comes along).
 */
public class PersonSelectionDialog extends Dialog<PersonSelectionDialog.Selection> {

    /**
     * Result: the IDs of the chosen persons, or {@code null} if all are chosen
     * (then persons added later count as well).
     */
    public record Selection(Set<String> ids) {
    }

    private static final BooleanProperty NEVER = new SimpleBooleanProperty(false);
    private static final PseudoClass FIXED = PseudoClass.getPseudoClass("fixed");

    /** The persons who can be chosen. */
    private final Map<Person, BooleanProperty> checked = new LinkedHashMap<>();
    /** The persons who cannot be chosen: already here with the same data. */
    private final Set<Person> fixed = new HashSet<>();

    /**
     * For the calendar.
     *
     * @param selection the previous selection (IDs), {@code null} = all
     */
    public PersonSelectionDialog(Window owner, List<Person> persons, Set<String> selection) {
        this(owner, persons, selection, null, Texts.get("personSelection.title"), Texts.get("personSelection.header"),
                Texts.get("common.apply"), null);
    }

    /**
     * For an import: everybody is chosen at first, and at least one person has to be. Persons who are already here
     * with the same data are grey and cannot be chosen, but their relatives can.
     *
     * @param selection the previous selection when coming back to this window, {@code null} = all
     * @param status    how a person relates to those already here
     * @param summary   says what comes along with a selection
     */
    public static PersonSelectionDialog forImport(Window owner, List<Person> persons, Set<String> selection,
                                                  Function<Person, ImportComparison.Status> status,
                                                  Function<Selection, String> summary) {
        return new PersonSelectionDialog(owner, persons, selection, status, Texts.get("importChronicle.title"),
                Texts.get("importChronicle.choosePersons"), Texts.get("importChronicle.import"), summary);
    }

    private PersonSelectionDialog(Window owner, List<Person> persons, Set<String> selection,
                                  Function<Person, ImportComparison.Status> status, String title, String header,
                                  String applyText, Function<Selection, String> summary) {
        initOwner(owner);
        setTitle(title);
        setHeaderText(header);
        Dialogs.bookHeader(this, Help.button(summary == null ? "calendar-persons" : "import-persons"));
        for (Person person : persons) {
            if (status != null && status.apply(person) == ImportComparison.Status.PRESENT) {
                fixed.add(person);
            } else {
                checked.put(person,
                        new SimpleBooleanProperty(selection == null || selection.contains(person.getId())));
            }
        }

        TextField search = new TextField();
        search.setPromptText(Texts.get("personSelection.searchPrompt"));
        FilteredList<Person> visible = new FilteredList<>(FXCollections.observableArrayList(persons));
        search.textProperty().addListener((obs, old, text) ->
                visible.setPredicate(p -> PersonFormat.matches(p, text)));

        ListView<Person> list = new ListView<>(visible);
        list.setCellFactory(v -> new PersonCell(status));
        list.setPrefSize(380, 420);

        Button all = new Button(Texts.get("personSelection.all"));
        all.setOnAction(e -> tick(visible, true));
        Button none = new Button(Texts.get("personSelection.none"));
        none.setOnAction(e -> tick(visible, false));
        HBox buttons = new HBox(8, all, none);
        buttons.setAlignment(Pos.CENTER_LEFT);

        VBox content = new VBox(8, search, list, buttons);
        VBox.setVgrow(list, Priority.ALWAYS);
        content.setPadding(new Insets(10));
        getDialogPane().setContent(content);
        ButtonType apply = Dialogs.button(applyText, ButtonBar.ButtonData.OK_DONE);
        getDialogPane().getButtonTypes().addAll(apply, Dialogs.cancelButton());

        if (summary != null) {
            list.setPrefSize(520, 420);
            buttons.getChildren().add(relativesButton(list));
            content.getChildren().add(summaryLabel(summary, (Button) getDialogPane().lookupButton(apply)));
        }

        setResultConverter(button -> button == apply ? selection() : null);
    }

    private void tick(Collection<Person> persons, boolean on) {
        persons.stream().filter(checked::containsKey).forEach(p -> checked.get(p).set(on));
    }

    /** Name with check box; for an import also whether the person is already here. */
    private final class PersonCell extends CheckBoxListCell<Person> {

        PersonCell(Function<Person, ImportComparison.Status> status) {
            super(person -> checked.getOrDefault(person, NEVER));
            setConverter(new StringConverter<>() {
                @Override
                public String toString(Person person) {
                    return person == null ? "" : PersonFormat.listEntry(person)
                            + (status == null ? "" : suffix(status.apply(person)));
                }

                @Override
                public Person fromString(String text) {
                    return null;
                }
            });
        }

        @Override
        public void updateItem(Person person, boolean empty) {
            super.updateItem(person, empty);
            boolean isFixed = !empty && fixed.contains(person);
            pseudoClassStateChanged(FIXED, isFixed);
            if (getGraphic() != null) {
                getGraphic().setDisable(isFixed);
            }
        }
    }

    private static String suffix(ImportComparison.Status status) {
        return switch (status) {
            case NEW -> "";
            case PRESENT -> " " + Texts.get("importChronicle.status.present");
            case PARTIAL -> " " + Texts.get("importChronicle.status.partial");
            case CONFLICT -> " " + Texts.get("importChronicle.status.conflict");
        };
    }

    private Selection selection() {
        if (checked.values().stream().allMatch(BooleanProperty::get)) {
            return new Selection(null);
        }
        return new Selection(checked.entrySet().stream().filter(e -> e.getValue().get())
                .map(e -> e.getKey().getId()).collect(Collectors.toSet()));
    }

    /** "Choose relatives": ticks a group around the person marked in the list. */
    private Node relativesButton(ListView<Person> list) {
        MenuButton button = new MenuButton(Texts.get("personSelection.relatives"), null,
                relativesItem("ancestors", list, Relatives::ancestors),
                relativesItem("descendants", list, Relatives::descendants),
                relativesItem("branch", list, Relatives::branch));
        button.disableProperty().bind(list.getSelectionModel().selectedItemProperty().isNull());
        // on a box around it: a disabled button shows no tooltip
        StackPane box = new StackPane(button);
        Tooltip.install(box, new Tooltip(Texts.get("personSelection.relativesTooltip")));
        return box;
    }

    private MenuItem relativesItem(String key, ListView<Person> list, Function<Person, Set<Person>> group) {
        MenuItem item = new MenuItem(Texts.get("personSelection.relatives." + key));
        item.setOnAction(e -> {
            // while everybody is still chosen, adding would do nothing: then only this group is meant
            if (checked.values().stream().allMatch(BooleanProperty::get)) {
                checked.values().forEach(c -> c.set(false));
            }
            tick(group.apply(list.getSelectionModel().getSelectedItem()), true);
        });
        return item;
    }

    /** Follows the check boxes; without a chosen person {@code apply} is switched off. */
    private Label summaryLabel(Function<Selection, String> summary, Button apply) {
        Label label = Styles.label("", Styles.SECONDARY);
        label.setWrapText(true);
        label.setMaxWidth(520);
        label.setMinHeight(110);
        label.setAlignment(Pos.TOP_LEFT);
        Runnable update = () -> {
            Selection now = selection();
            apply.setDisable(checked.isEmpty() || now.ids() != null && now.ids().isEmpty());
            label.setText(summary.apply(now));
        };
        // "All" changes many check boxes at once: count only once afterwards
        AtomicBoolean pending = new AtomicBoolean();
        checked.values().forEach(c -> c.addListener((o, old, on) -> {
            if (pending.compareAndSet(false, true)) {
                Platform.runLater(() -> {
                    pending.set(false);
                    update.run();
                });
            }
        }));
        update.run();
        return label;
    }
}
