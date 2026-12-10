package de.familytreeviewer.ui;

import de.familytreeviewer.model.NameDays;
import javafx.geometry.Insets;
import javafx.scene.control.ButtonType;
import javafx.scene.control.Dialog;
import javafx.scene.control.ListView;
import javafx.scene.control.TextField;
import javafx.scene.input.MouseButton;
import javafx.scene.layout.VBox;
import javafx.stage.Window;

import java.time.MonthDay;

/**
 * Auswahl eines Namenstags aus einem Namenstagskalender. Viele Namen haben mehrere
 * Namenstage; der Nutzer wählt den passenden selbst.
 */
class NameDayListDialog extends Dialog<MonthDay> {

    /** @param query Suchtext zu Beginn, z. B. der erste Vorname der Person */
    NameDayListDialog(Window owner, NameDays.Calendar source, String query) {
        initOwner(owner);
        setTitle("Namenstag aus Liste wählen");
        setHeaderText("Namenstagskalender: " + source.title()
                + "\nViele Namen haben mehrere Namenstage: bitte den passenden wählen.");

        NameDays calendar = NameDays.of(source);
        TextField search = new TextField(query);
        search.setPromptText("Name suchen, z. B. Józef oder jozef");
        ListView<NameDays.Entry> list = new ListView<>();
        list.setCellFactory(v -> NameDayField.entryCell());
        list.setPrefSize(340, 380);
        Runnable update = () -> {
            list.getItems().setAll(calendar.search(search.getText()));
            if (!list.getItems().isEmpty()) {
                list.getSelectionModel().selectFirst();
            }
        };
        search.textProperty().addListener((obs, old, text) -> update.run());
        update.run();

        VBox content = new VBox(8, search, list,
                Styles.hint("Quelle: " + source.source() + "."));
        content.setPadding(new Insets(10));
        getDialogPane().setContent(content);
        ButtonType choose = Dialogs.button("Übernehmen", javafx.scene.control.ButtonBar.ButtonData.OK_DONE);
        getDialogPane().getButtonTypes().addAll(choose, Dialogs.cancelButton());
        getDialogPane().lookupButton(choose).disableProperty()
                .bind(list.getSelectionModel().selectedItemProperty().isNull());

        list.setOnMouseClicked(e -> {
            if (e.getButton() == MouseButton.PRIMARY && e.getClickCount() == 2
                    && list.getSelectionModel().getSelectedItem() != null) {
                setResult(list.getSelectionModel().getSelectedItem().day());
                close();
            }
        });
        setOnShown(e -> {
            search.requestFocus();
            search.end();
        });
        setResultConverter(button -> button == choose && list.getSelectionModel().getSelectedItem() != null
                ? list.getSelectionModel().getSelectedItem().day()
                : null);
    }
}
