package cjherm.familytreeviewer.ui.person;

import cjherm.familytreeviewer.model.NameDays;
import cjherm.familytreeviewer.texts.Texts;
import cjherm.familytreeviewer.ui.common.Dialogs;
import cjherm.familytreeviewer.ui.common.Styles;
import cjherm.familytreeviewer.ui.format.NameDayCalendars;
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
 * Choice of a name day from a name day calendar. Many names have several name days; the
 * user picks the matching one.
 */
class NameDayListDialog extends Dialog<MonthDay> {

    /** @param query initial search text, e.g. the person's first given name */
    NameDayListDialog(Window owner, NameDays.Calendar source, String query) {
        initOwner(owner);
        setTitle(Texts.get("nameDayList.title"));
        setHeaderText(Texts.get("nameDayList.header", NameDayCalendars.title(source)));
        Dialogs.bookHeader(this);

        NameDays calendar = NameDays.of(source);
        TextField search = new TextField(query);
        search.setPromptText(Texts.get("nameDayList.searchPrompt"));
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
                Styles.hint(Texts.get("nameDayList.source", NameDayCalendars.source(source))));
        content.setPadding(new Insets(10));
        getDialogPane().setContent(content);
        ButtonType choose = Dialogs.button(Texts.get("common.apply"), javafx.scene.control.ButtonBar.ButtonData.OK_DONE);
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
