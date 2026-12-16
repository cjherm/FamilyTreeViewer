package cjherm.familytreeviewer.ui.person;

import cjherm.familytreeviewer.model.Person;
import cjherm.familytreeviewer.texts.Texts;
import cjherm.familytreeviewer.ui.common.Styles;
import cjherm.familytreeviewer.ui.format.PersonFormat;
import javafx.collections.FXCollections;
import javafx.collections.transformation.FilteredList;
import javafx.geometry.Insets;
import javafx.scene.Node;
import javafx.scene.control.ListCell;
import javafx.scene.control.ListView;
import javafx.scene.control.TextField;
import javafx.scene.input.KeyCode;
import javafx.scene.input.MouseButton;
import javafx.scene.layout.VBox;
import javafx.stage.Popup;

import java.util.List;
import java.util.function.Consumer;

/**
 * Small choice window with a search field and a person list. Clicking a person selects
 * them and closes the window.
 */
public final class PersonPicker {

    private PersonPicker() {
    }

    public static void show(Node owner, double screenX, double screenY, String title, List<Person> persons,
                     Consumer<Person> onPick) {
        Popup popup = new Popup();
        popup.setAutoHide(true);
        popup.setHideOnEscape(true);

        FilteredList<Person> filtered = new FilteredList<>(FXCollections.observableArrayList(persons));
        TextField search = new TextField();
        search.setPromptText(Texts.get("search.prompt"));
        search.textProperty().addListener((obs, old, text) ->
                filtered.setPredicate(p -> PersonFormat.matches(p, text)));

        ListView<Person> list = new ListView<>(filtered);
        list.setPrefSize(280, 260);
        list.setCellFactory(lv -> new ListCell<>() {
            @Override
            protected void updateItem(Person person, boolean empty) {
                super.updateItem(person, empty);
                setText(empty || person == null ? null : PersonFormat.listEntry(person));
            }
        });

        Runnable pickSelected = () -> {
            Person selected = list.getSelectionModel().getSelectedItem();
            if (selected == null && !filtered.isEmpty()) {
                selected = filtered.get(0);
            }
            if (selected != null) {
                popup.hide();
                onPick.accept(selected);
            }
        };
        list.setOnMouseClicked(e -> {
            if (e.getButton() == MouseButton.PRIMARY && list.getSelectionModel().getSelectedItem() != null) {
                pickSelected.run();
            }
        });
        list.setOnKeyPressed(e -> {
            if (e.getCode() == KeyCode.ENTER) {
                pickSelected.run();
            }
        });
        search.setOnAction(e -> pickSelected.run());
        search.setOnKeyPressed(e -> {
            if (e.getCode() == KeyCode.DOWN) {
                list.requestFocus();
                list.getSelectionModel().selectFirst();
            }
        });

        VBox box = new VBox(6, Styles.bold(title), search, list);
        box.setPadding(new Insets(8));
        Styles.style(box, "person-picker");
        popup.getContent().add(box);
        popup.show(owner, screenX, screenY);
        search.requestFocus();
    }
}
