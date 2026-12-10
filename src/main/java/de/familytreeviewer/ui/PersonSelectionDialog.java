package de.familytreeviewer.ui;

import de.familytreeviewer.model.Person;
import javafx.beans.property.BooleanProperty;
import javafx.beans.property.SimpleBooleanProperty;
import javafx.collections.FXCollections;
import javafx.collections.transformation.FilteredList;
import javafx.geometry.Insets;
import javafx.geometry.Pos;
import javafx.scene.control.Button;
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

/** Auswahl von Personen mit Häkchen und Suchfeld. */
class PersonSelectionDialog extends Dialog<PersonSelectionDialog.Selection> {

    /**
     * Ergebnis: die IDs der gewählten Personen, oder {@code null}, wenn alle gewählt sind
     * (dann zählen auch später hinzukommende Personen).
     */
    record Selection(Set<String> ids) {
    }

    private final Map<Person, BooleanProperty> checked = new LinkedHashMap<>();

    /** @param selection die bisherige Auswahl (IDs), {@code null} = alle */
    PersonSelectionDialog(Window owner, List<Person> persons, Set<String> selection) {
        initOwner(owner);
        setTitle("Personen auswählen");
        setHeaderText("Welche Personen sollen im Kalender erscheinen?");
        for (Person person : persons) {
            checked.put(person, new SimpleBooleanProperty(selection == null || selection.contains(person.getId())));
        }

        TextField search = new TextField();
        search.setPromptText("Suchen …");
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

        Button all = new Button("Alle");
        all.setOnAction(e -> visible.forEach(p -> checked.get(p).set(true)));
        Button none = new Button("Keine");
        none.setOnAction(e -> visible.forEach(p -> checked.get(p).set(false)));
        HBox buttons = new HBox(8, all, none);
        buttons.setAlignment(Pos.CENTER_LEFT);

        VBox content = new VBox(8, search, list, buttons);
        content.setPadding(new Insets(10));
        getDialogPane().setContent(content);
        getDialogPane().getButtonTypes().addAll(ButtonType.OK, Dialogs.cancelButton());

        setResultConverter(button -> {
            if (button != ButtonType.OK) {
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
