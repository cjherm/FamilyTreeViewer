package de.familytreeviewer.ui;

import de.familytreeviewer.model.ImageTag;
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
 * Markierung einer Person auf einem Bild: Kreis um die Stelle mit dem Namen darunter.
 * Lässt sich mit der Maus verschieben; ein Klick ohne Verschieben meldet {@code onClick}.
 */
final class TagMarker extends VBox {

    static final double RADIUS = 16;
    /** Ab dieser Mausbewegung (Pixel) gilt ein Klick als Verschieben. */
    private static final double DRAG_THRESHOLD = 4;

    private double startX;
    private double startY;
    private boolean dragged;

    /**
     * @param tag     die Markierung (muss eine Stelle haben)
     * @param name    angezeigter Name der Person
     * @param width   angezeigte Breite des Bildes
     * @param height  angezeigte Höhe des Bildes
     * @param onMoved erhält die Markierung an der neuen Stelle, nachdem sie verschoben wurde
     * @param onClick wird bei einem einfachen Klick aufgerufen
     */
    TagMarker(ImageTag tag, String name, double width, double height,
              Consumer<ImageTag> onMoved, Consumer<MouseEvent> onClick) {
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
        Tooltip.install(this, new Tooltip(name + "\nZiehen zum Verschieben, Klicken für weitere Möglichkeiten"));

        // Kreismittelpunkt liegt auf der markierten Stelle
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
                onMoved.accept(new ImageTag(tag.personId(),
                        (px + getTranslateX()) / width, (py + getTranslateY()) / height));
            } else {
                setTranslateX(0);
                setTranslateY(0);
                onClick.accept(e);
            }
        });
        // Klick nicht an das Bild weitergeben (würde sonst eine neue Markierung anlegen)
        setOnMouseClicked(Event::consume);
    }
}
