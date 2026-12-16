package cjherm.familytreeviewer.ui.common;

import cjherm.familytreeviewer.log.Log;
import cjherm.familytreeviewer.texts.Texts;

import javafx.scene.control.Alert;
import javafx.scene.control.ButtonBar;
import javafx.scene.control.ButtonType;
import javafx.stage.Window;

/** Uniform messages and questions. */
public final class Dialogs {

    private Dialogs() {
    }

    /** Button "Cancel"; also chosen when the window is closed. */
    public static ButtonType cancelButton() {
        return new ButtonType(Texts.get("common.cancel"), ButtonBar.ButtonData.CANCEL_CLOSE);
    }

    public static ButtonType button(String text, ButtonBar.ButtonData data) {
        return new ButtonType(text, data);
    }

    /**
     * Shows a question and waits for the answer.
     *
     * @param owner   owner window, or {@code null}
     * @param buttons buttons; one of them should be {@link ButtonBar.ButtonData#CANCEL_CLOSE}
     * @return the chosen button; the cancel button when the window is closed
     */
    public static ButtonType ask(Window owner, Alert.AlertType type, String title, String header, String text,
                          ButtonType... buttons) {
        Alert alert = new Alert(type, text, buttons);
        if (owner != null) {
            alert.initOwner(owner);
        }
        alert.setTitle(title);
        alert.setHeaderText(header);
        return alert.showAndWait().orElse(fallback(buttons));
    }

    /** Error message with an understandable text for the exception (see {@link ErrorText}). */
    public static void error(Window owner, String title, String header, Exception e) {
        // every error the user sees is in the log too (with the stack trace)
        Log.error("ui", "Error shown: " + title + " / " + header, e);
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
