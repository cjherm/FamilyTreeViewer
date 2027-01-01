package cjherm.familytreeviewer.ui.settings;

import cjherm.familytreeviewer.config.AppSettings;
import cjherm.familytreeviewer.log.Log;
import cjherm.familytreeviewer.log.LogFiles;
import cjherm.familytreeviewer.texts.Texts;
import cjherm.familytreeviewer.ui.common.Dialogs;
import cjherm.familytreeviewer.ui.common.ErrorText;
import cjherm.familytreeviewer.windows.FileAssociation;
import javafx.geometry.Pos;
import javafx.scene.control.Button;
import javafx.scene.control.ButtonType;
import javafx.scene.control.CheckBox;
import javafx.scene.control.Spinner;
import javafx.scene.layout.HBox;
import javafx.scene.layout.Region;
import javafx.stage.Window;

import java.io.IOException;
import java.util.function.Supplier;

/** The short sections of the settings dialog, each a few rows. */
final class SmallSettings {

    private SmallSettings() {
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
            grid.help("settings-windows");
            grid.section(Texts.get("settings.windows"));
            grid.wide(fileAssociation);
            grid.hint(available
                    ? Texts.get("settings.fileAssociationHint")
                    : Texts.get("settings.fileAssociationUnavailable"));
        }

        /** Registers or unregisters {@code .chronik} and {@code .ged} with Windows if the check box was changed. */
        @Override
        public void save() {
            boolean wanted = fileAssociation.isSelected();
            if (!FileAssociation.isAvailable() || wanted == AppSettings.isFileAssociationEnabled()) {
                return;
            }
            AppSettings.setFileAssociationEnabled(wanted);
            try {
                if (wanted) {
                    FileAssociation.register(Texts.get("fileAssociation.typeName"),
                            Texts.get("fileAssociation.gedcomTypeName"));
                } else {
                    FileAssociation.unregister();
                }
            } catch (IOException e) {
                String text = ErrorText.of(e) + (wanted ? "\n" + Texts.get("settings.registerFailedText") : "");
                Dialogs.failure(owner, e, "settings.title",
                        Texts.get(wanted ? "settings.registerFailed" : "settings.unregisterFailed"), text, ButtonType.OK);
            }
        }
    }

    /** "Editing": the number of undo steps. */
    static final class Editing implements SettingsSection {
        private final Spinner<Integer> maxUndoSteps = SettingsGrid.spinner(AppSettings.MIN_UNDO_STEPS_SETTING,
                AppSettings.MAX_UNDO_STEPS_SETTING, AppSettings.getMaxUndoSteps());

        @Override
        public void addTo(SettingsGrid grid) {
            grid.help("settings-editing");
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

            grid.help("settings-logs");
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

        private void openLogFolder() {
            Dialogs.openLogFolder(dialog.get());
        }
    }
}
