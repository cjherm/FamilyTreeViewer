package cjherm.familytreeviewer.ui.settings;

import cjherm.familytreeviewer.config.AppSettings;
import cjherm.familytreeviewer.log.Log;
import cjherm.familytreeviewer.log.LogFiles;
import cjherm.familytreeviewer.model.NameDays;
import cjherm.familytreeviewer.texts.Texts;
import cjherm.familytreeviewer.ui.common.Browser;
import cjherm.familytreeviewer.ui.common.Dialogs;
import cjherm.familytreeviewer.ui.common.Theme;
import cjherm.familytreeviewer.ui.format.NameDayCalendars;
import cjherm.familytreeviewer.windows.FileAssociation;
import javafx.geometry.Pos;
import javafx.scene.control.Alert;
import javafx.scene.control.Button;
import javafx.scene.control.ButtonBar;
import javafx.scene.control.ButtonType;
import javafx.scene.control.CheckBox;
import javafx.scene.control.ComboBox;
import javafx.scene.control.Spinner;
import javafx.scene.layout.HBox;
import javafx.scene.layout.Region;
import javafx.stage.Window;

import java.io.IOException;
import java.nio.file.Files;
import java.util.function.Supplier;

/** The short sections of the settings dialog, each a few rows. */
final class SmallSettings {

    private SmallSettings() {
    }

    /** "Appearance": the colour scheme. */
    static final class Appearance implements SettingsSection {
        private final ComboBox<Theme> theme = new ComboBox<>();

        @Override
        public void addTo(SettingsGrid grid) {
            theme.getItems().setAll(Theme.values());
            theme.setValue(Theme.named(AppSettings.getTheme()));
            grid.section(Texts.get("settings.appearance"));
            grid.row(Texts.get("settings.theme"), theme);
        }

        @Override
        public void save() {
            AppSettings.setTheme(theme.getValue().name());
        }

        Theme theme() {
            return theme.getValue();
        }
    }

    /** "Name days": on/off and the calendar; switching off deletes the name days of the open chronicle. */
    static final class NameDaySettings implements SettingsSection {
        private final CheckBox nameDays = new CheckBox(Texts.get("settings.useNameDays"));
        private final ComboBox<NameDays.Calendar> calendar = new ComboBox<>();

        @Override
        public void addTo(SettingsGrid grid) {
            nameDays.setSelected(AppSettings.isNameDaysEnabled());
            calendar.setConverter(NameDayCalendars.converter());
            calendar.getItems().setAll(NameDays.Calendar.values());
            calendar.setValue(AppSettings.getNameDayCalendar());
            calendar.disableProperty().bind(nameDays.selectedProperty().not());
            Button addCalendar = new Button(Texts.get("settings.addCalendar"));
            addCalendar.setDisable(true); // adding own calendars: not implemented yet

            grid.section(Texts.get("calendar.nameDays"));
            grid.wide(nameDays);
            grid.row(Texts.get("settings.nameDayCalendar"), new HBox(8, calendar, addCalendar));
            grid.hint(Texts.get("settings.nameDaysHint"));
        }

        @Override
        public void save() {
            AppSettings.setNameDaysEnabled(nameDays.isSelected());
            AppSettings.setNameDayCalendar(calendar.getValue());
        }

        /**
         * Asks before name days are switched off while the open chronicle has some.
         *
         * @return {@code false} if the user cancelled (the dialog stays open)
         */
        boolean confirm(Window window, long nameDaysInFile) {
            boolean disabling = AppSettings.isNameDaysEnabled() && !nameDays.isSelected();
            if (!disabling || nameDaysInFile == 0) {
                return true;
            }
            ButtonType remove = Dialogs.button(Texts.get("settings.disableNameDaysButton"),
                    ButtonBar.ButtonData.OK_DONE);
            return Dialogs.ask(window, Alert.AlertType.WARNING,
                    Texts.get("settings.disableNameDaysTitle"), Texts.get("settings.disableNameDaysHeader"),
                    Texts.count("settings.disableNameDaysText", nameDaysInFile),
                    remove, Dialogs.cancelButton()) == remove;
        }
    }

    /** "Windows": the {@code .chronik} file association. */
    static final class WindowsSettings implements SettingsSection {
        private final CheckBox fileAssociation = new CheckBox(Texts.get("settings.fileAssociation"));
        private final Window owner;

        /** @param owner for an error after OK */
        WindowsSettings(Window owner) {
            this.owner = owner;
        }

        @Override
        public void addTo(SettingsGrid grid) {
            boolean available = FileAssociation.isAvailable();
            fileAssociation.setSelected(AppSettings.isFileAssociationEnabled());
            fileAssociation.setDisable(!available);
            grid.section(Texts.get("settings.windows"));
            grid.wide(fileAssociation);
            grid.hint(available
                    ? Texts.get("settings.fileAssociationHint")
                    : Texts.get("settings.fileAssociationUnavailable"));
        }

        /** Registers or unregisters {@code .chronik} with Windows if the check box was changed. */
        @Override
        public void save() {
            boolean wanted = fileAssociation.isSelected();
            if (!FileAssociation.isAvailable() || wanted == AppSettings.isFileAssociationEnabled()) {
                return;
            }
            AppSettings.setFileAssociationEnabled(wanted);
            try {
                if (wanted) {
                    FileAssociation.register(Texts.get("fileAssociation.typeName"));
                } else {
                    FileAssociation.unregister();
                }
            } catch (IOException e) {
                Dialogs.error(owner, e, "settings.fileAssociationError",
                        wanted ? "settings.registerFailed" : "settings.unregisterFailed");
            }
        }
    }

    /** "Editing": the number of undo steps. */
    static final class Editing implements SettingsSection {
        private final Spinner<Integer> maxUndoSteps = SettingsGrid.spinner(AppSettings.MIN_UNDO_STEPS_SETTING,
                AppSettings.MAX_UNDO_STEPS_SETTING, AppSettings.getMaxUndoSteps());

        @Override
        public void addTo(SettingsGrid grid) {
            grid.section(Texts.get("settings.editing"));
            grid.row(Texts.get("settings.maxUndo"), maxUndoSteps);
        }

        @Override
        public void save() {
            AppSettings.setMaxUndoSteps(SettingsGrid.input(maxUndoSteps, AppSettings.MIN_UNDO_STEPS_SETTING,
                    AppSettings.MAX_UNDO_STEPS_SETTING));
        }
    }

    /** "Logs": how many log files are kept, detailed logging, open the folder. */
    static final class Logs implements SettingsSection {
        private final Spinner<Integer> maxLogFiles = SettingsGrid.spinner(AppSettings.MIN_LOG_FILES_SETTING,
                AppSettings.MAX_LOG_FILES_SETTING, AppSettings.getMaxLogFiles());
        private final CheckBox detailedLogging = new CheckBox(Texts.get("settings.detailedLogging"));
        private final Supplier<Window> dialog;

        /** @param dialog the settings dialog's window, for an error while it is open */
        Logs(Supplier<Window> dialog) {
            this.dialog = dialog;
        }

        @Override
        public void addTo(SettingsGrid grid) {
            Button openLogs = new Button(Texts.get("settings.openLogFolder"));
            openLogs.setMinWidth(Region.USE_PREF_SIZE);
            openLogs.setOnAction(e -> openLogFolder());
            HBox logRow = new HBox(12, maxLogFiles, openLogs);
            logRow.setAlignment(Pos.CENTER_LEFT);
            detailedLogging.setSelected(AppSettings.isDetailedLogging());

            grid.section(Texts.get("settings.logs"));
            grid.row(Texts.get("settings.maxLogFiles"), logRow);
            grid.wide(detailedLogging);
            grid.hint(Texts.get("settings.logsHint", LogFiles.directory()));
        }

        @Override
        public void save() {
            AppSettings.setMaxLogFiles(SettingsGrid.input(maxLogFiles, AppSettings.MIN_LOG_FILES_SETTING,
                    AppSettings.MAX_LOG_FILES_SETTING));
            LogFiles.prune(AppSettings.getMaxLogFiles()); // a lower limit takes effect at once
            AppSettings.setDetailedLogging(detailedLogging.isSelected());
            Log.setDebug(detailedLogging.isSelected());
        }

        /** Opens the log folder in Explorer (created if missing, so it can always be opened). */
        private void openLogFolder() {
            try {
                Files.createDirectories(LogFiles.directory());
                Browser.openFile(LogFiles.directory());
            } catch (IOException e) {
                Dialogs.error(dialog.get(), e, "settings.logs", "settings.openLogFolderFailed");
            }
        }
    }
}
