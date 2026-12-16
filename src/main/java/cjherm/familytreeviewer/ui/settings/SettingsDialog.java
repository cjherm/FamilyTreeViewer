package cjherm.familytreeviewer.ui.settings;

import cjherm.familytreeviewer.app.AppSettings;
import cjherm.familytreeviewer.app.FileAssociation;
import cjherm.familytreeviewer.log.Log;
import cjherm.familytreeviewer.log.LogFiles;
import cjherm.familytreeviewer.model.NameDays;
import cjherm.familytreeviewer.texts.Texts;
import cjherm.familytreeviewer.ui.common.Browser;
import cjherm.familytreeviewer.ui.common.Dialogs;
import cjherm.familytreeviewer.ui.common.Styles;
import cjherm.familytreeviewer.ui.common.Theme;
import cjherm.familytreeviewer.ui.common.ToggleSwitch;
import cjherm.familytreeviewer.ui.format.NameDayCalendars;
import cjherm.familytreeviewer.ui.main.StartWindow;
import cjherm.familytreeviewer.ui.update.UpdateFlow;
import cjherm.familytreeviewer.update.Updater;
import javafx.application.Platform;
import javafx.beans.binding.Bindings;
import javafx.event.ActionEvent;
import javafx.geometry.Insets;
import javafx.geometry.Pos;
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
import javafx.scene.layout.Region;
import javafx.stage.FileChooser;
import javafx.stage.Window;

import java.io.File;
import java.io.IOException;
import java.nio.file.Path;
import java.util.List;

/**
 * Settings of the application, grouped by section. New settings are added as another row in
 * the matching section (or as a new section).
 * <p>
 * Returns {@code true} if confirmed with OK and saved.
 */
public class SettingsDialog extends Dialog<Boolean> {

    /** Width of the language selection, so long names of added languages do not squeeze the dialog. */
    private static final double LANGUAGE_WIDTH = 170;

    private final CheckBox openLastFile = new CheckBox(StartWindow.AUTO_OPEN_TEXT);
    private final Spinner<Integer> maxUndoSteps = new Spinner<>();
    private final Spinner<Integer> maxLogFiles = new Spinner<>();
    private final CheckBox detailedLogging = new CheckBox(Texts.get("settings.detailedLogging"));
    private final ComboBox<Theme> theme = new ComboBox<>();
    private final ComboBox<Texts.Language> language = new ComboBox<>();
    private final CheckBox nameDays = new CheckBox(Texts.get("settings.useNameDays"));
    private final ComboBox<NameDays.Calendar> nameDayCalendar = new ComboBox<>();
    private final CheckBox fileAssociation = new CheckBox(Texts.get("settings.fileAssociation"));
    private final CheckBox autoUpdateCheck = new CheckBox(Texts.get("settings.autoUpdateCheck"));
    private final ToggleSwitch onlineAllowed = new ToggleSwitch(Texts.get("settings.onlineAllowed"));
    private final CheckBox onlineMap = new CheckBox(Texts.get("settings.onlineMap"));
    private final CheckBox placeSearch = new CheckBox(Texts.get("settings.placeSearch"));
    /** A downloaded update the user wants to install; the dialog then closes without saving. */
    private Updater.Staged stagedUpdate;

    private final GridPane grid = new GridPane();
    private int row;

    /**
     * @param nameDaysInFile number of persons with a name day in the open chronicle; when name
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
        maxLogFiles.setValueFactory(new SpinnerValueFactory.IntegerSpinnerValueFactory(
                AppSettings.MIN_LOG_FILES_SETTING, AppSettings.MAX_LOG_FILES_SETTING, AppSettings.getMaxLogFiles()));
        maxLogFiles.setEditable(true);
        maxLogFiles.setPrefWidth(100);
        theme.getItems().setAll(Theme.values());
        theme.setValue(AppSettings.getTheme());
        language.getItems().setAll(Texts.languages());
        language.setValue(language.getItems().stream()
                .filter(l -> l.id().equals(AppSettings.getLanguage())).findFirst()
                .orElse(Texts.language()));
        Button addLanguage = new Button(Texts.get("settings.addLanguage"));
        addLanguage.setOnAction(e -> addLanguage());
        Button removeLanguage = new Button(Texts.get("common.remove"));
        removeLanguage.disableProperty().bind(Bindings.createBooleanBinding(
                () -> language.getValue() == null || !language.getValue().isImported(), language.valueProperty()));
        removeLanguage.setOnAction(e -> removeLanguage());
        // fixed width: a long name of an added language must not squeeze the other columns
        language.setPrefWidth(LANGUAGE_WIDTH);
        language.setMaxWidth(LANGUAGE_WIDTH);
        addLanguage.setMinWidth(Region.USE_PREF_SIZE);
        removeLanguage.setMinWidth(Region.USE_PREF_SIZE);
        nameDays.setSelected(AppSettings.isNameDaysEnabled());
        nameDayCalendar.setConverter(NameDayCalendars.converter());
        nameDayCalendar.getItems().setAll(NameDays.Calendar.values());
        nameDayCalendar.setValue(AppSettings.getNameDayCalendar());
        nameDayCalendar.disableProperty().bind(nameDays.selectedProperty().not());
        Button addCalendar = new Button(Texts.get("settings.addCalendar"));
        addCalendar.setDisable(true); // adding own calendars: not implemented yet

        section(Texts.get("settings.general"));
        grid.add(openLastFile, 0, row++, 2, 1);
        grid.add(Styles.hint(Texts.get("settings.autoOpenHint")), 0, row++, 2, 1);
        grid.add(new Label(Texts.get("settings.language")), 0, row);
        grid.add(new HBox(8, language, addLanguage, removeLanguage), 1, row++);
        grid.add(Styles.hint(Texts.get("settings.languageHint")), 0, row++, 2, 1);
        grid.add(new Label(Texts.get("settings.version")), 0, row);
        grid.add(new Label(UpdateFlow.currentVersion()), 1, row++);

        section(Texts.get("settings.appearance"));
        grid.add(new Label(Texts.get("settings.theme")), 0, row);
        grid.add(theme, 1, row++);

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

        section(Texts.get("settings.logs"));
        grid.add(new Label(Texts.get("settings.maxLogFiles")), 0, row);
        Button openLogs = new Button(Texts.get("settings.openLogFolder"));
        openLogs.setMinWidth(Region.USE_PREF_SIZE);
        openLogs.setOnAction(e -> openLogFolder());
        HBox logRow = new HBox(12, maxLogFiles, openLogs);
        logRow.setAlignment(Pos.CENTER_LEFT);
        grid.add(logRow, 1, row++);
        detailedLogging.setSelected(AppSettings.isDetailedLogging());
        grid.add(detailedLogging, 0, row++, 2, 1);
        grid.add(Styles.hint(Texts.get("settings.logsHint", LogFiles.directory())), 0, row++, 2, 1);

        addOnlineSection();

        getDialogPane().setContent(grid);
        // language files in the texts folder may have been changed by hand: point out the ones that do not fit
        setOnShown(e -> Platform.runLater(this::showLanguageProblems));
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

    /** The update the user chose to install, or {@code null}; the caller installs it and exits. */
    public Updater.Staged stagedUpdate() {
        return stagedUpdate;
    }

    private void checkForUpdates() {
        // the button is only enabled while online functions are allowed in this dialog: clicking it
        // allows them for good, even if the dialog is cancelled afterwards
        AppSettings.setOnlineAllowed(true);
        Updater.Staged staged = UpdateFlow.checkByUser(getDialogPane().getScene().getWindow());
        if (staged != null) {
            stagedUpdate = staged;
            setResult(false); // closes the dialog; changed settings are not saved
            close();
        }
    }

    private boolean confirmRemoveNameDays(long count) {
        ButtonType remove = Dialogs.button(Texts.get("settings.disableNameDaysButton"), ButtonBar.ButtonData.OK_DONE);
        return Dialogs.ask(getDialogPane().getScene().getWindow(), Alert.AlertType.WARNING,
                Texts.get("settings.disableNameDaysTitle"), Texts.get("settings.disableNameDaysHeader"),
                Texts.count("settings.disableNameDaysText", count),
                remove, Dialogs.cancelButton()) == remove;
    }

    /**
     * "Online functions" at the bottom: the main switch turns all of them off or all of them on at
     * once; switched off, the single functions cannot be ticked (see {@code Http.Feature}).
     */
    private void addOnlineSection() {
        section(Texts.get("settings.online"));
        boolean updates = Updater.isAvailable();
        onlineAllowed.setSelected(AppSettings.isOnlineAllowed());
        onlineMap.setSelected(AppSettings.isOnlineMap());
        placeSearch.setSelected(AppSettings.isPlaceSearch());
        autoUpdateCheck.setSelected(AppSettings.isAutoUpdateCheck());
        onlineAllowed.selectedProperty().addListener((obs, was, allowed) -> {
            onlineMap.setSelected(allowed);
            placeSearch.setSelected(allowed);
            autoUpdateCheck.setSelected(allowed && updates);
        });
        onlineMap.disableProperty().bind(onlineAllowed.selectedProperty().not());
        // the place search only serves the map
        placeSearch.disableProperty().bind(onlineAllowed.selectedProperty().not().or(onlineMap.selectedProperty().not()));
        autoUpdateCheck.disableProperty().bind(onlineAllowed.selectedProperty().not().or(Bindings.createBooleanBinding(() -> !updates)));
        Button checkUpdates = new Button(Texts.get("settings.checkUpdates"));
        checkUpdates.setMinWidth(Region.USE_PREF_SIZE);
        checkUpdates.disableProperty().bind(onlineAllowed.selectedProperty().not().or(Bindings.createBooleanBinding(() -> !updates)));
        checkUpdates.setOnAction(e -> checkForUpdates());

        grid.add(onlineAllowed, 0, row++, 2, 1);
        grid.add(onlineMap, 0, row++, 2, 1);
        grid.add(placeSearch, 0, row++, 2, 1);
        HBox updateRow = new HBox(12, autoUpdateCheck, checkUpdates);
        updateRow.setAlignment(Pos.CENTER_LEFT);
        grid.add(updateRow, 0, row++, 2, 1);
        if (!updates) {
            grid.add(Styles.hint(Texts.get("settings.updatesUnavailable")), 0, row++, 2, 1);
        }
        grid.add(Styles.hint(Texts.get("settings.onlineHint")), 0, row++, 2, 1);
    }

    private void section(String title) {
        if (row > 0) {
            grid.add(new Separator(), 0, row++, 2, 1);
        }
        grid.add(Styles.bold(title), 0, row++, 2, 1);
    }

    private void save() {
        AppSettings.setOpenLastFileOnStartup(openLastFile.isSelected());
        if (Updater.isAvailable()) {
            AppSettings.setAutoUpdateCheck(autoUpdateCheck.isSelected());
        }
        AppSettings.setOnlineAllowed(onlineAllowed.isSelected());
        AppSettings.setOnlineMap(onlineMap.isSelected());
        AppSettings.setPlaceSearch(placeSearch.isSelected());
        AppSettings.setMaxUndoSteps(undoStepsInput());
        AppSettings.setMaxLogFiles(spinnerInput(maxLogFiles, AppSettings.MIN_LOG_FILES_SETTING,
                AppSettings.MAX_LOG_FILES_SETTING));
        LogFiles.prune(); // a lower limit takes effect at once
        AppSettings.setDetailedLogging(detailedLogging.isSelected());
        Log.setDebug(detailedLogging.isSelected());
        Log.info("settings", "Saved: " + AppSettings.summary());
        AppSettings.setTheme(theme.getValue());
        applyLanguage();
        AppSettings.setNameDaysEnabled(nameDays.isSelected());
        AppSettings.setNameDayCalendar(nameDayCalendar.getValue());
        applyFileAssociation();
        Theme.apply(theme.getValue());
    }

    /**
     * Adds a language file chosen by the user: files that are no language file for this program
     * are rejected; incomplete ones are added after a question (missing texts appear in English).
     */
    private void addLanguage() {
        Window owner = getDialogPane().getScene().getWindow();
        FileChooser chooser = new FileChooser();
        chooser.setTitle(Texts.get("language.chooseTitle"));
        chooser.getExtensionFilters().add(new FileChooser.ExtensionFilter(Texts.get("language.fileFilter"), "*.xml"));
        File chosen = chooser.showOpenDialog(owner);
        if (chosen == null) {
            return;
        }
        Path file = chosen.toPath();
        Texts.Check check;
        try {
            check = Texts.inspect(file);
        } catch (IOException e) {
            Dialogs.error(owner, Texts.get("language.addTitle"), Texts.get("language.invalidHeader"), e);
            return;
        }
        if (!check.missing().isEmpty()) {
            ButtonType add = Dialogs.button(Texts.get("language.add"), ButtonBar.ButtonData.YES);
            String examples = String.join(", ", check.missing().stream().limit(5).toList())
                    + (check.missing().size() > 5 ? ", …" : "");
            if (Dialogs.ask(owner, Alert.AlertType.WARNING, Texts.get("language.addTitle"),
                    Texts.get("language.incompleteHeader", check.name()),
                    Texts.get("language.incompleteText", check.missing().size(), check.total(), examples),
                    add, Dialogs.cancelButton()) != add) {
                return;
            }
        }
        if (Texts.isImported(file)) {
            ButtonType replace = Dialogs.button(Texts.get("language.replace"), ButtonBar.ButtonData.YES);
            if (Dialogs.ask(owner, Alert.AlertType.CONFIRMATION, Texts.get("language.addTitle"),
                    Texts.get("language.replaceHeader", file.getFileName()), Texts.get("language.replaceText"),
                    replace, Dialogs.cancelButton()) != replace) {
                return;
            }
        }
        try {
            Texts.Language added = Texts.importLanguage(file);
            language.getItems().setAll(Texts.languages());
            language.setValue(language.getItems().stream().filter(l -> l.id().equals(added.id())).findFirst()
                    .orElse(null));
        } catch (IOException e) {
            Dialogs.error(owner, Texts.get("language.addTitle"), Texts.get("language.copyFailed"), e);
        }
    }

    /** Lists language files that are rejected or incomplete (they are read anew each time the settings open). */
    private void showLanguageProblems() {
        List<String> problems = Texts.problems();
        if (!problems.isEmpty()) {
            Dialogs.ask(getDialogPane().getScene().getWindow(), Alert.AlertType.WARNING,
                    Texts.get("language.problemsTitle"), Texts.get("language.problemsHeader"),
                    String.join("\n\n", problems), ButtonType.OK);
        }
    }

    /** Removes the selected added language; if it was the stored language, the default language is stored. */
    private void removeLanguage() {
        Window owner = getDialogPane().getScene().getWindow();
        Texts.Language selected = language.getValue();
        ButtonType remove = Dialogs.button(Texts.get("common.remove"), ButtonBar.ButtonData.YES);
        if (Dialogs.ask(owner, Alert.AlertType.CONFIRMATION, Texts.get("language.removeTitle"),
                Texts.get("language.removeHeader", selected), Texts.get("language.removeText"),
                remove, Dialogs.cancelButton()) != remove) {
            return;
        }
        try {
            Texts.removeLanguage(selected);
        } catch (IOException e) {
            Dialogs.error(owner, Texts.get("language.removeTitle"), Texts.get("language.removeFailed"), e);
            return;
        }
        if (selected.id().equals(AppSettings.getLanguage())) {
            AppSettings.setLanguage(Texts.DEFAULT_FILE);
        }
        language.getItems().setAll(Texts.languages());
        language.setValue(language.getItems().stream().filter(l -> l.id().equals(AppSettings.getLanguage()))
                .findFirst().orElse(language.getItems().get(0)));
    }

    /** Stores a changed language and tells the user that it applies after a restart. */
    private void applyLanguage() {
        Texts.Language chosen = language.getValue();
        if (chosen == null || chosen.id().equals(AppSettings.getLanguage())) {
            return;
        }
        if (chosen.path() != null) {
            try {
                Texts.inspect(chosen.path()); // may have been deleted or changed since the settings opened
            } catch (IOException e) {
                Dialogs.error(getOwner(), Texts.get("settings.languageTitle"),
                        Texts.get("language.unavailableHeader"), e);
                return;
            }
        }
        AppSettings.setLanguage(chosen.id());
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
    /** Opens the log folder in Explorer (created if missing, so it can always be opened). */
    private void openLogFolder() {
        try {
            java.nio.file.Files.createDirectories(LogFiles.directory());
            Browser.openFile(LogFiles.directory());
        } catch (IOException e) {
            Dialogs.error(getDialogPane().getScene().getWindow(), Texts.get("settings.logs"),
                    Texts.get("settings.openLogFolderFailed"), e);
        }
    }

    /** The typed value (also if Enter was not pressed), limited to the range. */
    private static int spinnerInput(Spinner<Integer> spinner, int min, int max) {
        try {
            int value = Integer.parseInt(spinner.getEditor().getText().trim());
            return Math.max(min, Math.min(max, value));
        } catch (NumberFormatException e) {
            return spinner.getValue();
        }
    }

    private int undoStepsInput() {
        try {
            int value = Integer.parseInt(maxUndoSteps.getEditor().getText().trim());
            return Math.max(AppSettings.MIN_UNDO_STEPS_SETTING, Math.min(AppSettings.MAX_UNDO_STEPS_SETTING, value));
        } catch (NumberFormatException e) {
            return maxUndoSteps.getValue();
        }
    }
}
