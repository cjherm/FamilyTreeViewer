package cjherm.familytreeviewer.ui.common;

import javafx.animation.TranslateTransition;
import javafx.geometry.Insets;
import javafx.geometry.Pos;
import javafx.scene.control.ContentDisplay;
import javafx.scene.control.ToggleButton;
import javafx.scene.layout.Region;
import javafx.scene.layout.StackPane;
import javafx.util.Duration;

/**
 * On/off switch (track with a sliding knob) with an optional text to the right of it.
 * <p>
 * Technically a {@link ToggleButton}, so focus, the space key, {@code selectedProperty()} and screen
 * readers work as usual; the look comes from {@code app.css} ({@code .toggle-switch}).
 */
public class ToggleSwitch extends ToggleButton {

    private static final double TRACK_WIDTH = 38;
    private static final double TRACK_HEIGHT = 20;
    private static final double KNOB_SIZE = 16;
    /** Distance the knob moves between off (left) and on (right). */
    private static final double TRAVEL = TRACK_WIDTH - KNOB_SIZE - 4;

    private final Region knob = new Region();

    public ToggleSwitch(String text) {
        super(text);
        Styles.style(this, "toggle-switch");
        Region track = Styles.style(new Region(), "switch-track");
        track.setPrefSize(TRACK_WIDTH, TRACK_HEIGHT);
        track.setMinSize(TRACK_WIDTH, TRACK_HEIGHT);
        track.setMaxSize(TRACK_WIDTH, TRACK_HEIGHT);
        Styles.style(knob, "switch-knob");
        knob.setPrefSize(KNOB_SIZE, KNOB_SIZE);
        knob.setMinSize(KNOB_SIZE, KNOB_SIZE);
        knob.setMaxSize(KNOB_SIZE, KNOB_SIZE);
        StackPane graphic = new StackPane(track, knob);
        StackPane.setAlignment(knob, Pos.CENTER_LEFT);
        StackPane.setMargin(knob, new Insets(0, 0, 0, 2));
        setGraphic(graphic);
        setContentDisplay(ContentDisplay.LEFT);
        setGraphicTextGap(10);
        knob.setTranslateX(isSelected() ? TRAVEL : 0);
        selectedProperty().addListener((obs, was, on) -> {
            if (getScene() == null || getScene().getWindow() == null || !getScene().getWindow().isShowing()) {
                knob.setTranslateX(on ? TRAVEL : 0); // set before showing: no animation
                return;
            }
            TranslateTransition slide = new TranslateTransition(Duration.millis(120), knob);
            slide.setToX(on ? TRAVEL : 0);
            slide.play();
        });
    }
}
