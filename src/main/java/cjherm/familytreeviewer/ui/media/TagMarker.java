package cjherm.familytreeviewer.ui.media;

import cjherm.familytreeviewer.model.MediaTag;
import cjherm.familytreeviewer.texts.Texts;
import javafx.event.Event;
import javafx.geometry.Pos;
import javafx.scene.Cursor;
import javafx.scene.control.Label;
import javafx.scene.control.Tooltip;
import javafx.scene.input.MouseEvent;
import javafx.scene.layout.StackPane;
import javafx.scene.layout.VBox;
import javafx.scene.paint.Color;
import javafx.scene.shape.Circle;

import java.util.function.Consumer;

/**
 * Tag of a person on an image: a circle around the spot with the name below it.
 * Can be dragged with the mouse; a click without dragging reports {@code onClick}.
 */
final class TagMarker extends VBox {

    static final double RADIUS = 16;
    /** From this mouse movement (pixels) on, a click counts as dragging. */
    private static final double DRAG_THRESHOLD = 4;

    private double startX;
    private double startY;
    private boolean dragged;

    /**
     * @param tag     the tag (must have a spot)
     * @param name    shown name of the person
     * @param width   shown width of the image
     * @param height  shown height of the image
     * @param onMoved receives the tag at the new spot after it was dragged
     * @param onClick called on a simple click
     */
    TagMarker(MediaTag tag, String name, double width, double height,
              Consumer<MediaTag> onMoved, Consumer<MouseEvent> onClick) {
        super(2);
        Circle ring = new Circle(RADIUS, Color.TRANSPARENT);
        ring.setStroke(Color.WHITE);
        ring.setStrokeWidth(3);
        Circle inner = new Circle(RADIUS - 2.5, Color.TRANSPARENT);
        inner.setStroke(Color.web("#c62828"));
        inner.setStrokeWidth(1.5);

        Label label = new Label(name);
        label.setStyle("-fx-background-color: rgba(0,0,0,0.7); -fx-text-fill: white; "
                + "-fx-padding: 1 6 1 6; -fx-background-radius: 3;");

        getChildren().addAll(new StackPane(ring, inner), label);
        setAlignment(Pos.TOP_CENTER);
        setCursor(Cursor.HAND);
        Tooltip.install(this, new Tooltip(Texts.get("tag.tooltip", name)));

        // the circle's centre lies on the tagged spot
        double px = tag.x() * width;
        double py = tag.y() * height;
        layoutXProperty().bind(widthProperty().divide(-2).add(px));
        setLayoutY(py - RADIUS);

        setOnMousePressed(e -> {
            startX = e.getSceneX();
            startY = e.getSceneY();
            dragged = false;
            e.consume();
        });
        setOnMouseDragged(e -> {
            double dx = e.getSceneX() - startX;
            double dy = e.getSceneY() - startY;
            dragged |= Math.hypot(dx, dy) > DRAG_THRESHOLD;
            setTranslateX(dx);
            setTranslateY(dy);
            e.consume();
        });
        setOnMouseReleased(e -> {
            e.consume();
            if (dragged) {
                onMoved.accept(new MediaTag(tag.personId(),
                        (px + getTranslateX()) / width, (py + getTranslateY()) / height));
            } else {
                setTranslateX(0);
                setTranslateY(0);
                onClick.accept(e);
            }
        });
        // do not pass the click on to the image (it would create a new tag)
        setOnMouseClicked(Event::consume);
    }
}
