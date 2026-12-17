package cjherm.familytreeviewer.ui.common;

import cjherm.familytreeviewer.log.Log;
import cjherm.familytreeviewer.texts.Texts;

import javafx.scene.Node;
import javafx.scene.control.Alert;
import javafx.scene.control.ButtonBar;
import javafx.scene.control.ButtonType;
import javafx.stage.Window;

/** Uniform messages and questions: every alert of the program goes through here. */
public final class Dialogs {

    private Dialogs() {
    }

    /** Button "Cancel"; also chosen when the window is closed. */
    public static ButtonType cancelButton() {
        return new ButtonType(Texts.get("common.cancel"), ButtonBar.ButtonData.CANCEL_CLOSE);
    }

    /** A button with its own text; {@code data} decides its place and whether closing the window chooses it. */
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
        return show(new Alert(type, text, buttons), owner, title, header, buttons);
    }

    /**
     * Shows a question with own content (e.g. a wrapping text and a list) and waits for the answer.
     *
     * @see #ask(Window, Alert.AlertType, String, String, String, ButtonType...)
     */
    public static ButtonType ask(Window owner, Alert.AlertType type, String title, String header, Node content,
                                 ButtonType... buttons) {
        Alert alert = new Alert(type, "", buttons);
        alert.getDialogPane().setContent(content);
        return show(alert, owner, title, header, buttons);
    }

    private static ButtonType show(Alert alert, Window owner, String title, String header, ButtonType[] buttons) {
        if (owner != null) {
            alert.initOwner(owner);
        }
        alert.setTitle(title);
        alert.setHeaderText(header);
        return alert.showAndWait().orElse(fallback(buttons));
    }

    /**
     * Error message with an understandable text for the exception (see {@link ErrorText}).
     *
     * @param titleKey   text key of the window title
     * @param headerKey  text key of the header, filled with {@code headerArgs}
     */
    public static void error(Window owner, Exception e, String titleKey, String headerKey, Object... headerArgs) {
        // every error the user sees is in the log too (with the stack trace); the keys keep the log English and
        // free of personal data
        Log.error("ui", "Error shown: " + titleKey + " / " + headerKey, e);
        Alert alert = new Alert(Alert.AlertType.ERROR);
        if (owner != null) {
            alert.initOwner(owner);
        }
        alert.setTitle(Texts.get(titleKey));
        alert.setHeaderText(Texts.get(headerKey, headerArgs));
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
