package cjherm.familytreeviewer.ui.settings;

import cjherm.familytreeviewer.config.AppSettings;
import cjherm.familytreeviewer.log.Log;
import cjherm.familytreeviewer.texts.Texts;
import cjherm.familytreeviewer.ui.common.Dialogs;
import cjherm.familytreeviewer.ui.update.UpdateFlow;
import cjherm.familytreeviewer.update.Updater;
import javafx.application.Platform;
import javafx.event.ActionEvent;
import javafx.scene.control.ButtonBar;
import javafx.scene.control.ButtonType;
import javafx.scene.control.Dialog;
import javafx.stage.Window;

import java.util.List;
import java.util.function.Supplier;

/**
 * Settings of the application, one {@link SettingsSection} per topic. New settings are added as another row in
 * the matching section (or as a new section).
 * <p>
 * Returns {@code true} if confirmed with OK and saved.
 */
public class SettingsDialog extends Dialog<Boolean> {

    private final SmallSettings.NameDaySettings nameDays = new SmallSettings.NameDaySettings();
    /** A downloaded update the user wants to install; the dialog then closes without saving. */
    private Updater.Staged stagedUpdate;
    private final GeneralSettings general;

    /**
     * @param nameDaysInFile number of persons with a name day in the open chronicle; when name
     *                       days are disabled, the user is warned that they will be deleted
     */
    public SettingsDialog(Window owner, long nameDaysInFile) {
        initOwner(owner);
        setTitle(Texts.get("settings.title"));
        setHeaderText(null);
        Dialogs.bookHeader(this);

        Supplier<Window> window = () -> getDialogPane().getScene().getWindow();
        general = new GeneralSettings(window, owner);
        List<SettingsSection> sections = List.of(general, nameDays,
                new SmallSettings.WindowsSettings(owner), new SmallSettings.Editing(), new SmallSettings.Logs(window),
                new OnlineSettings(this::checkForUpdates));
        SettingsGrid grid = new SettingsGrid();
        sections.forEach(section -> section.addTo(grid));

        getDialogPane().setContent(grid.pane());
        // language files in the texts folder may have been changed by hand: point out the ones that do not fit
        setOnShown(e -> Platform.runLater(general::showLanguageProblems));
        ButtonType apply = Dialogs.button(Texts.get("common.apply"), ButtonBar.ButtonData.OK_DONE);
        getDialogPane().getButtonTypes().addAll(apply, Dialogs.cancelButton());
        getDialogPane().lookupButton(apply).addEventFilter(ActionEvent.ACTION, e -> {
            if (!nameDays.confirm(window.get(), nameDaysInFile)) {
                e.consume(); // dialog stays open
            }
        });
        setResultConverter(button -> {
            if (button != apply) {
                return false;
            }
            sections.forEach(SettingsSection::save);
            Log.info("settings", "Saved: " + AppSettings.summary());
            return true;
        });
    }

    /**
     * Whether the user chose to restart the program now (after changing the language); the caller closes what is
     * open (asking about unsaved changes), requests the restart and exits.
     */
    public boolean restartRequested() {
        return general.restartRequested();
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
}
