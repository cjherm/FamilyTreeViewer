package cjherm.familytreeviewer.ui.main;

import cjherm.familytreeviewer.chronicle.Autosave;
import cjherm.familytreeviewer.texts.Texts;
import cjherm.familytreeviewer.ui.common.Dialogs;
import javafx.scene.control.Alert;
import javafx.scene.control.ButtonBar;
import javafx.scene.control.ButtonType;
import javafx.stage.Window;

import java.nio.file.Path;
import java.time.ZoneId;
import java.time.format.DateTimeFormatter;

/**
 * Prompt on opening when there are unsaved changes from an earlier session (e.g. after a
 * crash). Deliberately brief (user's wish): file and time of the last change.
 */
public final class RecoveryPrompt {

    public enum Choice { RESTORE, DISCARD, CANCEL }

    private RecoveryPrompt() {
    }

    public static Choice ask(Window owner, Path file, Autosave.Recovery recovery) {
        DateTimeFormatter time = DateTimeFormatter.ofPattern(Texts.get("common.dateTimeFormat"));
        // the same question when only an edit dialog was left open (user's wish)
        String text = Texts.get("recovery.text", file.getFileName(),
                time.format(recovery.changedAt().atZone(ZoneId.systemDefault())));

        ButtonType restore = Dialogs.button(Texts.get("recovery.restore"), ButtonBar.ButtonData.YES);
        ButtonType discard = Dialogs.button(Texts.get("recovery.discard"), ButtonBar.ButtonData.NO);
        while (true) {
            ButtonType result = Dialogs.ask(owner, Alert.AlertType.WARNING, Texts.get("recovery.title"),
                    Texts.get("recovery.header"), text,
                    restore, discard, Dialogs.cancelButton());
            if (result == restore) {
                return Choice.RESTORE;
            }
            if (result != discard) {
                return Choice.CANCEL;
            }
            if (confirmDiscard(owner)) {
                return Choice.DISCARD;
            }
            // "Cancel" in the confirmation: back to the first question
        }
    }

    /** Discarding cannot be undone, so it is confirmed once more (user's wish). */
    private static boolean confirmDiscard(Window owner) {
        ButtonType discardAnyway = Dialogs.button(Texts.get("recovery.discardAnyway"), ButtonBar.ButtonData.OK_DONE);
        return Dialogs.ask(owner, Alert.AlertType.WARNING, Texts.get("recovery.title"),
                Texts.get("recovery.confirmHeader"), Texts.get("recovery.confirmText"),
                discardAnyway, Dialogs.cancelButton()) == discardAnyway;
    }
}
