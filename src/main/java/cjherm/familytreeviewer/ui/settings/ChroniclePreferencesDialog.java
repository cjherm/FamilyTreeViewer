package cjherm.familytreeviewer.ui.settings;

import cjherm.familytreeviewer.model.ChroniclePreferences;
import cjherm.familytreeviewer.model.MediaStorage;
import cjherm.familytreeviewer.model.NameDays;
import cjherm.familytreeviewer.texts.Texts;
import cjherm.familytreeviewer.ui.common.Dialogs;
import cjherm.familytreeviewer.ui.format.NameDayCalendars;
import cjherm.familytreeviewer.ui.help.Help;
import javafx.event.ActionEvent;
import javafx.scene.control.Alert;
import javafx.scene.control.Button;
import javafx.scene.control.ButtonBar;
import javafx.scene.control.ButtonType;
import javafx.scene.control.CheckBox;
import javafx.scene.control.ComboBox;
import javafx.scene.control.Dialog;
import javafx.scene.control.RadioButton;
import javafx.scene.control.ToggleGroup;
import javafx.scene.layout.HBox;
import javafx.stage.Window;

import java.util.Optional;

/**
 * The Chronicle Preferences ("Chronik-Präferenzen"): the settings of the open chronicle (see
 * {@link ChroniclePreferences}), separate from the program's settings: the name days (on/off, calendar) and what
 * happens to added media files. The caller stores the choice in the chronicle (one undo step).
 */
public final class ChroniclePreferencesDialog {

    /**
     * What the user chose.
     *
     * @param preferences    the new preferences
     * @param removeNameDays name days were switched off and the persons' name days are to be removed (confirmed)
     */
    public record Choice(ChroniclePreferences preferences, boolean removeNameDays) {
    }

    private ChroniclePreferencesDialog() {
    }

    /**
     * Shows the dialog.
     *
     * @param current        the chronicle's preferences now
     * @param nameDaysInFile number of persons with a name day; switching name days off asks before they are removed
     * @return the choice, or empty on "Cancel"
     */
    public static Optional<Choice> show(Window owner, ChroniclePreferences current, long nameDaysInFile) {
        Dialog<Choice> dialog = new Dialog<>();
        dialog.initOwner(owner);
        dialog.setTitle(Texts.get("chroniclePreferences.title"));
        dialog.setHeaderText(null);
        Dialogs.bookHeader(dialog, Help.button("chronicle-preferences"));

        CheckBox nameDays = new CheckBox(Texts.get("settings.useNameDays"));
        nameDays.setSelected(current.nameDays());
        ComboBox<NameDays.Calendar> calendar = new ComboBox<>();
        calendar.setConverter(NameDayCalendars.converter());
        calendar.getItems().setAll(NameDays.Calendar.values());
        calendar.setValue(current.calendar());
        calendar.disableProperty().bind(nameDays.selectedProperty().not());
        Button addCalendar = new Button(Texts.get("settings.addCalendar"));
        addCalendar.setDisable(true); // adding own calendars: not implemented yet

        SettingsGrid grid = new SettingsGrid();
        grid.hint(Texts.get("chroniclePreferences.hint"));
        grid.help("preferences-name-days");
        grid.section(Texts.get("calendar.nameDays"));
        grid.wide(nameDays);
        grid.row(Texts.get("settings.nameDayCalendar"), new HBox(8, calendar, addCalendar));
        grid.hint(Texts.get("settings.nameDaysHint"));

        ToggleGroup storage = new ToggleGroup();
        RadioButton copy = new RadioButton(Texts.get("chroniclePreferences.mediaCopy"));
        RadioButton link = new RadioButton(Texts.get("chroniclePreferences.mediaLink"));
        copy.setToggleGroup(storage);
        link.setToggleGroup(storage);
        (current.media() == MediaStorage.LINK ? link : copy).setSelected(true);
        grid.help("preferences-media");
        grid.section(Texts.get("chroniclePreferences.media"));
        grid.wide(copy);
        grid.wide(link);
        grid.hint(Texts.get("chroniclePreferences.mediaHint"));
        dialog.getDialogPane().setContent(grid.pane());

        ButtonType apply = Dialogs.button(Texts.get("common.apply"), ButtonBar.ButtonData.OK_DONE);
        dialog.getDialogPane().getButtonTypes().addAll(apply, Dialogs.cancelButton());
        boolean[] remove = {false};
        dialog.getDialogPane().lookupButton(apply).addEventFilter(ActionEvent.ACTION, e -> {
            boolean disabling = current.nameDays() && !nameDays.isSelected();
            remove[0] = disabling && nameDaysInFile > 0;
            if (remove[0] && !confirmRemove(dialog.getDialogPane().getScene().getWindow(), nameDaysInFile)) {
                e.consume(); // dialog stays open
            }
        });
        dialog.setResultConverter(button -> button == apply
                ? new Choice(new ChroniclePreferences(nameDays.isSelected(), calendar.getValue(),
                        link.isSelected() ? MediaStorage.LINK : MediaStorage.COPY), remove[0])
                : null);
        return dialog.showAndWait();
    }

    /** Asks before name days are switched off while the chronicle has some. @return {@code true} = remove them */
    private static boolean confirmRemove(Window window, long nameDaysInFile) {
        ButtonType remove = Dialogs.button(Texts.get("settings.disableNameDaysButton"), ButtonBar.ButtonData.OK_DONE);
        return Dialogs.ask(window, Alert.AlertType.WARNING,
                Texts.get("settings.disableNameDaysTitle"), Texts.get("settings.disableNameDaysHeader"),
                Texts.count("settings.disableNameDaysText", nameDaysInFile),
                remove, Dialogs.cancelButton()) == remove;
    }
}
