package de.familytreeviewer.ui;

import javafx.scene.control.Alert;
import javafx.scene.control.ButtonBar;
import javafx.scene.control.ButtonType;
import javafx.stage.Window;

/** Einheitliche Meldungen und Rückfragen. */
public final class Dialogs {

    private Dialogs() {
    }

    /** Schaltfläche „Abbrechen“; wird auch beim Schließen des Fensters gewählt. */
    static ButtonType cancelButton() {
        return new ButtonType("Abbrechen", ButtonBar.ButtonData.CANCEL_CLOSE);
    }

    static ButtonType button(String text, ButtonBar.ButtonData data) {
        return new ButtonType(text, data);
    }

    /**
     * Zeigt eine Rückfrage und wartet auf die Antwort.
     *
     * @param owner   Besitzerfenster, oder {@code null}
     * @param buttons Schaltflächen; eine davon sollte {@link ButtonBar.ButtonData#CANCEL_CLOSE} sein
     * @return die gewählte Schaltfläche; beim Schließen des Fensters die Abbrechen-Schaltfläche
     */
    static ButtonType ask(Window owner, Alert.AlertType type, String title, String header, String text,
                          ButtonType... buttons) {
        Alert alert = new Alert(type, text, buttons);
        if (owner != null) {
            alert.initOwner(owner);
        }
        alert.setTitle(title);
        alert.setHeaderText(header);
        return alert.showAndWait().orElse(fallback(buttons));
    }

    /** Fehlermeldung mit verständlichem Text zur Ausnahme (siehe {@link ErrorText}). */
    public static void error(Window owner, String title, String header, Exception e) {
        Alert alert = new Alert(Alert.AlertType.ERROR);
        if (owner != null) {
            alert.initOwner(owner);
        }
        alert.setTitle(title);
        alert.setHeaderText(header);
        alert.setContentText(ErrorText.of(e));
        alert.showAndWait();
    }

    private static ButtonType fallback(ButtonType[] buttons) {
        for (ButtonType b : buttons) {
            if (b.getButtonData() == ButtonBar.ButtonData.CANCEL_CLOSE) {
                return b;
            }
        }
        return ButtonType.CANCEL;
    }
}
