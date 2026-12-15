package de.familytreeviewer.ui;

import de.familytreeviewer.model.Autosave;
import javafx.scene.control.Alert;
import javafx.scene.control.ButtonBar;
import javafx.scene.control.ButtonType;
import javafx.stage.Window;

import java.nio.file.Path;
import java.time.ZoneId;
import java.time.format.DateTimeFormatter;

/**
 * Rückfrage beim Öffnen, wenn es ungespeicherte Änderungen aus einer früheren Sitzung gibt
 * (z. B. nach einem Absturz). Bewusst knapp gehalten (Wunsch des Nutzers): Datei und Zeitpunkt
 * der letzten Änderung.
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
