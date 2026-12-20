package cjherm.familytreeviewer.ui.person;

import cjherm.familytreeviewer.model.Person;
import cjherm.familytreeviewer.texts.Texts;
import cjherm.familytreeviewer.ui.common.Dialogs;
import cjherm.familytreeviewer.ui.format.PersonFormat;
import javafx.beans.property.BooleanProperty;
import javafx.beans.property.SimpleBooleanProperty;
import javafx.collections.FXCollections;
import javafx.collections.transformation.FilteredList;
import javafx.geometry.Insets;
import javafx.geometry.Pos;
import javafx.scene.control.Button;
import javafx.scene.control.ButtonBar;
import javafx.scene.control.ButtonType;
import javafx.scene.control.Dialog;
import javafx.scene.control.ListView;
import javafx.scene.control.TextField;
import javafx.scene.control.cell.CheckBoxListCell;
import javafx.scene.layout.HBox;
import javafx.scene.layout.VBox;
import javafx.stage.Window;
import javafx.util.StringConverter;

import java.util.LinkedHashMap;
import java.util.List;
import java.util.Map;
import java.util.Set;
import java.util.stream.Collectors;

/** Choice of persons with check boxes and a search field. */
public class PersonSelectionDialog extends Dialog<PersonSelectionDialog.Selection> {

    /**
     * Result: the IDs of the chosen persons, or {@code null} if all are chosen
     * (then persons added later count as well).
     */
    public record Selection(Set<String> ids) {
    }

    private final Map<Person, BooleanProperty> checked = new LinkedHashMap<>();

    /** @param selection the previous selection (IDs), {@code null} = all */
    public PersonSelectionDialog(Window owner, List<Person> persons, Set<String> selection) {
        initOwner(owner);
        setTitle(Texts.get("personSelection.title"));
        setHeaderText(Texts.get("personSelection.header"));
        Dialogs.bookHeader(this);
        for (Person person : persons) {
            checked.put(person, new SimpleBooleanProperty(selection == null || selection.contains(person.getId())));
        }

        TextField search = new TextField();
        search.setPromptText(Texts.get("personSelection.searchPrompt"));
        FilteredList<Person> visible = new FilteredList<>(FXCollections.observableArrayList(persons));
        search.textProperty().addListener((obs, old, text) ->
                visible.setPredicate(p -> PersonFormat.matches(p, text)));

        ListView<Person> list = new ListView<>(visible);
        list.setCellFactory(CheckBoxListCell.forListView(checked::get, new StringConverter<>() {
            @Override
            public String toString(Person person) {
                return person == null ? "" : PersonFormat.listEntry(person);
            }

            @Override
            public Person fromString(String text) {
                return null;
            }
        }));
        list.setPrefSize(380, 420);

        Button all = new Button(Texts.get("personSelection.all"));
        all.setOnAction(e -> visible.forEach(p -> checked.get(p).set(true)));
        Button none = new Button(Texts.get("personSelection.none"));
        none.setOnAction(e -> visible.forEach(p -> checked.get(p).set(false)));
        HBox buttons = new HBox(8, all, none);
        buttons.setAlignment(Pos.CENTER_LEFT);

        VBox content = new VBox(8, search, list, buttons);
        content.setPadding(new Insets(10));
        getDialogPane().setContent(content);
        ButtonType apply = Dialogs.button(Texts.get("common.apply"), ButtonBar.ButtonData.OK_DONE);
        getDialogPane().getButtonTypes().addAll(apply, Dialogs.cancelButton());

        setResultConverter(button -> {
            if (button != apply) {
                return null;
            }
            if (checked.values().stream().allMatch(BooleanProperty::get)) {
                return new Selection(null);
            }
            return new Selection(checked.entrySet().stream().filter(e -> e.getValue().get())
                    .map(e -> e.getKey().getId()).collect(Collectors.toSet()));
        });
    }
}
