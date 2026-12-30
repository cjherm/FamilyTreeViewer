package cjherm.familytreeviewer.ui.main;

import cjherm.familytreeviewer.ui.common.Styles;
import javafx.scene.SnapshotParameters;
import javafx.scene.control.ContentDisplay;
import javafx.scene.control.ToggleButton;
import javafx.scene.image.Image;
import javafx.scene.image.ImageView;
import javafx.scene.paint.Color;
import javafx.scene.text.FontSmoothingType;
import javafx.scene.text.Text;
import javafx.scene.transform.Scale;
import javafx.stage.Window;

/**
 * A bookmark on the edge of the book with vertical text: on the right it reads from top to bottom, on the left
 * from bottom to top.
 * <p>
 * Rotated text looks jagged in JavaFX (it cannot use the smoothing of horizontal text), so the button itself is
 * not rotated: the text is drawn horizontally into a picture whose pixels are then turned by exactly 90°. Font and
 * colour come from the stylesheet ({@code -fx-font}, {@code -fx-text-fill}); the picture is drawn again whenever
 * they change (e.g. bold and dark when selected) and for the screen's scaling.
 */
final class BookmarkButton extends ToggleButton {

    private final boolean left;
    private final ImageView view = new ImageView();

    /** @param left on the left edge of the book (text from bottom to top) */
    BookmarkButton(String text, boolean left) {
        super(text);
        this.left = left;
        Styles.style(this, left ? "left" : "right");
        setGraphic(view);
        setContentDisplay(ContentDisplay.GRAPHIC_ONLY); // the text stays for screen readers
        textFillProperty().addListener(o -> redraw());
        fontProperty().addListener(o -> redraw());
        textProperty().addListener(o -> redraw());
        sceneProperty().addListener((obs, old, scene) -> {
            if (scene != null) {
                scene.windowProperty().addListener((o, oldWindow, window) -> watchScale(window));
                watchScale(scene.getWindow());
            }
        });
        redraw();
    }

    private void watchScale(Window window) {
        if (window != null) {
            window.outputScaleXProperty().addListener(o -> redraw());
            redraw();
        }
    }

    /** Pixels per layout unit of the screen the window is on (1 at 100 % scaling). */
    private double scale() {
        Window window = getScene() == null ? null : getScene().getWindow();
        return window == null ? 1 : window.getOutputScaleX();
    }

    private void redraw() {
        double scale = scale();
        Text text = new Text(getText());
        text.setFont(getFont());
        text.setFill(getTextFill());
        text.setFontSmoothingType(FontSmoothingType.GRAY);
        SnapshotParameters parameters = new SnapshotParameters();
        parameters.setFill(Color.TRANSPARENT);
        parameters.setTransform(new Scale(scale, scale));
        Image turned = ImageTurn.turn(text.snapshot(parameters, null), left);
        view.setImage(turned);
        view.setFitWidth(turned.getWidth() / scale);
        view.setFitHeight(turned.getHeight() / scale);
    }
}
