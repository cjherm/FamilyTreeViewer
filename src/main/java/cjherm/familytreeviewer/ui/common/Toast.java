package cjherm.familytreeviewer.ui.common;

import javafx.animation.FadeTransition;
import javafx.animation.PauseTransition;
import javafx.animation.SequentialTransition;
import javafx.scene.control.Label;
import javafx.stage.Popup;
import javafx.stage.Window;
import javafx.util.Duration;

/** Short message in the middle of a window that fades out by itself (a click hides it at once). */
public final class Toast {

    private static final Duration SHOWN = Duration.seconds(3);
    private static final Duration FADE = Duration.millis(400);

    /** The toast currently shown, so a new one replaces it instead of piling up. */
    private static Popup current;

    private Toast() {
    }

    public static void show(Window owner, String text) {
        if (current != null) {
            current.hide();
        }
        Label label = Styles.style(new Label(text), "toast");
        label.setWrapText(true);
        label.setMaxWidth(Math.max(300, owner.getWidth() * 0.5));
        Popup popup = new Popup();
        popup.getContent().add(label);
        popup.setAutoHide(true);
        label.setOnMouseClicked(e -> popup.hide());
        current = popup;
        popup.setOnHidden(e -> {
            if (current == popup) {
                current = null;
            }
        });
        popup.show(owner);
        // centred in the window, once the size of the text is known
        popup.setX(owner.getX() + (owner.getWidth() - popup.getWidth()) / 2);
        popup.setY(owner.getY() + (owner.getHeight() - popup.getHeight()) / 2);

        FadeTransition fade = new FadeTransition(FADE, label);
        fade.setToValue(0);
        SequentialTransition life = new SequentialTransition(new PauseTransition(SHOWN), fade);
        life.setOnFinished(e -> popup.hide());
        life.play();
    }
}
