package cjherm.familytreeviewer.ui;

import cjherm.familytreeviewer.AppSettings;
import cjherm.familytreeviewer.FileAssociation;
import cjherm.familytreeviewer.model.NameDays;
import cjherm.familytreeviewer.texts.Texts;
import javafx.event.ActionEvent;
import javafx.geometry.Insets;
import javafx.scene.control.Alert;
import javafx.scene.control.Button;
import javafx.scene.control.ButtonBar;
import javafx.scene.control.ButtonType;
import javafx.scene.control.CheckBox;
import javafx.scene.control.ComboBox;
import javafx.scene.control.Dialog;
import javafx.scene.control.Label;
import javafx.scene.control.Separator;
import javafx.scene.control.Spinner;
import javafx.scene.control.SpinnerValueFactory;
import javafx.scene.layout.GridPane;
import javafx.scene.layout.HBox;
import javafx.stage.Window;

import java.io.IOException;

/**
 * Settings of the application, grouped by section. New settings are added as another row in
 * the matching section (or as a new section).
 * <p>
 * Returns {@code true} if confirmed with OK and saved.
 */
public class SettingsDialog extends Dialog<Boolean> {

    private final CheckBox openLastFile = new CheckBox(StartWindow.AUTO_OPEN_TEXT);
    private final Spinner<Integer> maxUndoSteps = new Spinner<>();
    private final ComboBox<Theme> theme = new ComboBox<>();
    private final ComboBox<MapService> mapService = new ComboBox<>();
    private final ComboBox<Texts.Language> language = new ComboBox<>();
    private final CheckBox nameDays = new CheckBox(Texts.get("settings.useNameDays"));
    private final ComboBox<NameDays.Calendar> nameDayCalendar = new ComboBox<>();
    private final CheckBox fileAssociation = new CheckBox(Texts.get("settings.fileAssociation"));

    private final GridPane grid = new GridPane();
    private int row;

    /**
     * @param nameDaysInFile number of persons with a name day in the open chronik; when name
     *                       days are disabled, the user is warned that they will be deleted
     */
    public SettingsDialog(Window owner, long nameDaysInFile) {
        initOwner(owner);
        setTitle(Texts.get("settings.title"));
        setHeaderText(null);

        grid.setHgap(12);
        grid.setVgap(10);
        grid.setPadding(new Insets(16));

        openLastFile.setSelected(AppSettings.isOpenLastFileOnStartup());
        maxUndoSteps.setValueFactory(new SpinnerValueFactory.IntegerSpinnerValueFactory(
                AppSettings.MIN_UNDO_STEPS_SETTING, AppSettings.MAX_UNDO_STEPS_SETTING,
                AppSettings.getMaxUndoSteps()));
        maxUndoSteps.setEditable(true);
        maxUndoSteps.setPrefWidth(100);
        theme.getItems().setAll(Theme.values());
        theme.setValue(AppSettings.getTheme());
        mapService.getItems().setAll(MapService.values());
        language.getItems().setAll(Texts.languages());
        language.setValue(language.getItems().stream()
                .filter(l -> l.file().equals(AppSettings.getLanguage())).findFirst()
                .orElse(Texts.language()));
        mapService.setValue(AppSettings.getMapService());
        nameDays.setSelected(AppSettings.isNameDaysEnabled());
        nameDayCalendar.getItems().setAll(NameDays.Calendar.values());
        nameDayCalendar.setValue(AppSettings.getNameDayCalendar());
        nameDayCalendar.disableProperty().bind(nameDays.selectedProperty().not());
        Button addCalendar = new Button(Texts.get("settings.addCalendar"));
        addCalendar.setDisable(true); // adding own calendars: not implemented yet

        section(Texts.get("settings.general"));
        grid.add(openLastFile, 0, row++, 2, 1);
        grid.add(Styles.hint(Texts.get("settings.autoOpenHint")), 0, row++, 2, 1);
        grid.add(new Label(Texts.get("settings.language")), 0, row);
        grid.add(language, 1, row++);
        grid.add(Styles.hint(Texts.get("settings.languageHint")), 0, row++, 2, 1);

        section(Texts.get("settings.appearance"));
        grid.add(new Label(Texts.get("settings.theme")), 0, row);
        grid.add(theme, 1, row++);

        section(Texts.get("settings.places"));
        grid.add(new Label(Texts.get("settings.mapService")), 0, row);
        grid.add(mapService, 1, row++);
        grid.add(Styles.hint(Texts.get("settings.mapServiceHint")), 0, row++, 2, 1);

        section(Texts.get("calendar.nameDays"));
        grid.add(nameDays, 0, row++, 2, 1);
        grid.add(new Label(Texts.get("settings.nameDayCalendar")), 0, row);
        grid.add(new HBox(8, nameDayCalendar, addCalendar), 1, row++);
        grid.add(Styles.hint(Texts.get("settings.nameDaysHint")), 0, row++, 2, 1);

        section(Texts.get("settings.windows"));
        boolean available = FileAssociation.isAvailable();
        fileAssociation.setSelected(AppSettings.isFileAssociationEnabled());
        fileAssociation.setDisable(!available);
        grid.add(fileAssociation, 0, row++, 2, 1);
        grid.add(Styles.hint(available
                ? Texts.get("settings.fileAssociationHint")
                : Texts.get("settings.fileAssociationUnavailable")),
                0, row++, 2, 1);

        section(Texts.get("settings.editing"));
        grid.add(new Label(Texts.get("settings.maxUndo")), 0, row);
        grid.add(maxUndoSteps, 1, row++);

        getDialogPane().setContent(grid);
        getDialogPane().getButtonTypes().addAll(ButtonType.OK, ButtonType.CANCEL);
        getDialogPane().lookupButton(ButtonType.OK).addEventFilter(ActionEvent.ACTION, e -> {
            boolean disabling = AppSettings.isNameDaysEnabled() && !nameDays.isSelected();
            if (disabling && nameDaysInFile > 0 && !confirmRemoveNameDays(nameDaysInFile)) {
                e.consume(); // dialog stays open
            }
        });
        setResultConverter(button -> {
            if (button != ButtonType.OK) {
                return false;
            }
            save();
            return true;
        });
    }

    private boolean confirmRemoveNameDays(long count) {
        ButtonType remove = Dialogs.button(Texts.get("settings.disableNameDaysButton"), ButtonBar.ButtonData.OK_DONE);
        return Dialogs.ask(getDialogPane().getScene().getWindow(), Alert.AlertType.WARNING,
                Texts.get("settings.disableNameDaysTitle"), Texts.get("settings.disableNameDaysHeader"),
                Texts.count("settings.disableNameDaysText", count),
                remove, Dialogs.cancelButton()) == remove;
    }

    private void section(String title) {
        if (row > 0) {
            grid.add(new Separator(), 0, row++, 2, 1);
        }
        grid.add(Styles.bold(title), 0, row++, 2, 1);
    }

    private void save() {
        AppSettings.setOpenLastFileOnStartup(openLastFile.isSelected());
        AppSettings.setMaxUndoSteps(undoStepsInput());
        AppSettings.setTheme(theme.getValue());
        AppSettings.setMapService(mapService.getValue());
        applyLanguage();
        AppSettings.setNameDaysEnabled(nameDays.isSelected());
        AppSettings.setNameDayCalendar(nameDayCalendar.getValue());
        applyFileAssociation();
        Theme.apply(theme.getValue());
    }

    /** Stores a changed language and tells the user that it applies after a restart. */
    private void applyLanguage() {
        Texts.Language chosen = language.getValue();
        if (chosen == null || chosen.file().equals(AppSettings.getLanguage())) {
            return;
        }
        AppSettings.setLanguage(chosen.file());
        Dialogs.ask(getOwner(), Alert.AlertType.INFORMATION, Texts.get("settings.languageTitle"),
                Texts.get("settings.languageChanged", chosen.name()), Texts.get("settings.languageRestart"),
                ButtonType.OK);
    }

    /** Registers or unregisters {@code .chronik} with Windows if the check box was changed. */
    private void applyFileAssociation() {
        boolean wanted = fileAssociation.isSelected();
        if (!FileAssociation.isAvailable() || wanted == AppSettings.isFileAssociationEnabled()) {
            return;
        }
        AppSettings.setFileAssociationEnabled(wanted);
        try {
            if (wanted) {
                FileAssociation.register();
            } else {
                FileAssociation.unregister();
            }
        } catch (IOException e) {
            Dialogs.error(getOwner(), Texts.get("settings.fileAssociationError"),
                    Texts.get(wanted ? "settings.registerFailed" : "settings.unregisterFailed"), e);
        }
    }

    /** Also take a number that was only typed in (not yet confirmed with Enter). */
    private int undoStepsInput() {
        try {
            int value = Integer.parseInt(maxUndoSteps.getEditor().getText().trim());
            return Math.max(AppSettings.MIN_UNDO_STEPS_SETTING, Math.min(AppSettings.MAX_UNDO_STEPS_SETTING, value));
        } catch (NumberFormatException e) {
            return maxUndoSteps.getValue();
        }
    }
}
