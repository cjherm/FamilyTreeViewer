package cjherm.familytreeviewer.ui.main;

import cjherm.familytreeviewer.log.Log;
import cjherm.familytreeviewer.texts.Texts;
import cjherm.familytreeviewer.ui.common.Dialogs;
import cjherm.familytreeviewer.update.Updater;
import javafx.scene.control.ButtonBar;
import javafx.scene.control.ButtonType;
import javafx.stage.Window;

import java.io.IOException;

/** Starts installing a downloaded update, shared by the main window and the start window. */
final class UpdateInstall {

    private UpdateInstall() {
    }

    /**
     * Starts the update script; on failure shows the error.
     *
     * @return {@code true} if the program must exit now so the update can replace it
     */
    static boolean start(Window owner, Updater.Staged staged) {
        Log.info("update", "Installing version " + staged.version() + "; the program exits");
        try {
            Updater.install(staged);
            return true;
        } catch (IOException e) {
            ButtonType openLogs = Dialogs.button(Texts.get("common.openLogFolder"), ButtonBar.ButtonData.LEFT);
            if (Dialogs.failure(owner, e, "update.title", Texts.get("update.installFailedHeader"),
                    Texts.get("update.installFailedText"), openLogs, ButtonType.OK) == openLogs) {
                Dialogs.openLogFolder(owner);
            }
            return false;
        }
    }
}
