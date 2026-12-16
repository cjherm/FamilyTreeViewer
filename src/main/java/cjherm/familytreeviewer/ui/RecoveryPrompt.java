package cjherm.familytreeviewer.ui;

import cjherm.familytreeviewer.model.Autosave;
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

    private static final DateTimeFormatter TIME = DateTimeFormatter.ofPattern("dd.MM.yyyy, HH:mm 'Uhr'");

    private RecoveryPrompt() {
    }

    public static Choice ask(Window owner, Path file, Autosave.Recovery recovery) {
        String text = "„" + file.getFileName() + "“ wurde zuletzt nicht gespeichert.\n"
                + "Letzte Änderung: " + TIME.format(recovery.changedAt().atZone(ZoneId.systemDefault()));

        ButtonType restore = Dialogs.button("Wiederherstellen", ButtonBar.ButtonData.YES);
        ButtonType discard = Dialogs.button("Verwerfen", ButtonBar.ButtonData.NO);
        ButtonType result = Dialogs.ask(owner, Alert.AlertType.WARNING, "Ungespeicherte Änderungen",
                "Ungespeicherte Änderungen wiederherstellen?", text,
                restore, discard, Dialogs.cancelButton());
        if (result == restore) {
            return Choice.RESTORE;
        }
        return result == discard ? Choice.DISCARD : Choice.CANCEL;
    }
}
