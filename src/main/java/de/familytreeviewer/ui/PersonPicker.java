package de.familytreeviewer.ui;

import de.familytreeviewer.model.Person;
import javafx.collections.FXCollections;
import javafx.collections.transformation.FilteredList;
import javafx.geometry.Insets;
import javafx.scene.Node;
import javafx.scene.control.Label;
import javafx.scene.control.ListCell;
import javafx.scene.control.ListView;
import javafx.scene.control.TextField;
import javafx.scene.input.KeyCode;
import javafx.scene.input.MouseButton;
import javafx.scene.layout.VBox;
import javafx.stage.Popup;

import java.util.List;
import java.util.Locale;
import java.util.function.Consumer;

/**
 * Kleines Auswahlfenster mit Suchfeld und Personenliste. Ein Klick auf eine Person
 * wählt sie aus und schließt das Fenster.
 */
final class PersonPicker {

    private PersonPicker() {
    }

    static void show(Node owner, double screenX, double screenY, String title, List<Person> persons,
                     Consumer<Person> onPick) {
        Popup popup = new Popup();
        popup.setAutoHide(true);
        popup.setHideOnEscape(true);

        FilteredList<Person> filtered = new FilteredList<>(FXCollections.observableArrayList(persons));
        TextField search = new TextField();
        search.setPromptText("Person suchen …");
        search.textProperty().addListener((obs, old, text) -> {
            String query = text.trim().toLowerCase(Locale.ROOT);
            filtered.setPredicate(p -> query.isEmpty()
                    || PersonFormat.listEntry(p).toLowerCase(Locale.ROOT).contains(query)
                    || p.getFullName().toLowerCase(Locale.ROOT).contains(query));
        });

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

        Label heading = new Label(title);
        heading.setStyle("-fx-font-weight: bold;");
        VBox box = new VBox(6, heading, search, list);
        box.setPadding(new Insets(8));
        box.setStyle("-fx-background-color: -fx-background; -fx-border-color: #888; "
                + "-fx-effect: dropshadow(gaussian, rgba(0,0,0,0.35), 10, 0, 0, 3);");
        popup.getContent().add(box);
        popup.show(owner, screenX, screenY);
        search.requestFocus();
    }
}
