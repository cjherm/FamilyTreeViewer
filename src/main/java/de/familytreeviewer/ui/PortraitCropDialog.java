package de.familytreeviewer.ui;

import de.familytreeviewer.model.Portrait;
import javafx.geometry.Insets;
import javafx.geometry.Pos;
import javafx.geometry.Rectangle2D;
import javafx.scene.Cursor;
import javafx.scene.control.ButtonType;
import javafx.scene.control.Dialog;
import javafx.scene.control.Label;
import javafx.scene.control.Slider;
import javafx.scene.image.Image;
import javafx.scene.image.ImageView;
import javafx.scene.input.MouseEvent;
import javafx.scene.input.ScrollEvent;
import javafx.scene.layout.HBox;
import javafx.scene.layout.Pane;
import javafx.scene.layout.StackPane;
import javafx.scene.layout.VBox;
import javafx.scene.paint.Color;
import javafx.scene.shape.Rectangle;
import javafx.scene.shape.Shape;
import javafx.stage.Window;

/**
 * „Porträt zuschneiden“: ein quadratischer Ausschnitt wird mit der Maus verschoben
 * (ziehen oder ins Bild klicken) und mit dem Regler bzw. dem Mausrad vergrößert oder verkleinert.
 * Liefert das neue Porträt, oder nichts bei „Abbrechen“.
 */
final class PortraitCropDialog extends Dialog<Portrait> {

    private static final double MAX_VIEW_WIDTH = 640;
    private static final double MAX_VIEW_HEIGHT = 480;
    private static final double PREVIEW_SIZE = 120;

    private final Image image;
    private final double scale;
    private final double minSide;
    private final double maxSide;

    private final Pane canvas = new Pane();
    private final Rectangle frame = new Rectangle();
    private final ImageView preview;
    private final Slider sizeSlider = new Slider();
    private Shape shade;

    /** Ausschnitt in Pixeln des Bildes. */
    private double left;
    private double top;
    private double side;
    private double dragOffsetX;
    private double dragOffsetY;

    /**
     * @param image   das vollständig geladene Bild
     * @param initial Ausgangsausschnitt (bestimmt auch Person und Bilddatei des Ergebnisses)
     */
    PortraitCropDialog(Window owner, String personName, Image image, Portrait initial) {
        this.image = image;
        double w = image.getWidth();
        double h = image.getHeight();
        this.scale = Math.min(1, Math.min(MAX_VIEW_WIDTH / w, MAX_VIEW_HEIGHT / h));
        this.maxSide = Math.min(w, h);
        this.minSide = Portrait.MIN_SIZE * maxSide;
        double[] square = initial.pixelSquare(w, h);
        left = square[0];
        top = square[1];
        side = square[2];

        initOwner(owner);
        setTitle("Porträt zuschneiden");
        setHeaderText("Porträt von „" + personName + "“");

        ImageView view = new ImageView(image);
        view.setFitWidth(w * scale);
        view.setFitHeight(h * scale);
        frame.setFill(Color.TRANSPARENT);
        frame.setStroke(Color.WHITE);
        frame.setStrokeWidth(2);
        frame.setMouseTransparent(true);
        canvas.getChildren().addAll(view, frame);
        canvas.setPrefSize(w * scale, h * scale);
        canvas.setMinSize(w * scale, h * scale);
        canvas.setMaxSize(w * scale, h * scale);
        canvas.setCursor(Cursor.MOVE);
        canvas.setOnMousePressed(this::onPress);
        canvas.setOnMouseDragged(this::onDrag);
        canvas.setOnScroll(this::onScroll);

        preview = new ImageView(image);
        preview.setFitWidth(PREVIEW_SIZE);
        preview.setFitHeight(PREVIEW_SIZE);
        preview.setSmooth(true);
        StackPane previewFrame = new StackPane(preview);
        previewFrame.setMaxSize(PREVIEW_SIZE, PREVIEW_SIZE);
        Styles.style(previewFrame, "portrait");

        sizeSlider.setMin(minSide);
        sizeSlider.setMax(maxSide);
        sizeSlider.setValue(side);
        sizeSlider.setPrefWidth(PREVIEW_SIZE);
        sizeSlider.valueProperty().addListener((obs, old, value) -> {
            if (value.doubleValue() != side) {
                resize(value.doubleValue());
            }
        });

        VBox panel = new VBox(8, Styles.bold("Vorschau"), previewFrame,
                new Label("Größe des Ausschnitts:"), sizeSlider,
                Styles.hint("Ausschnitt mit der Maus verschieben oder ins Bild klicken. "
                        + "Größe auch mit dem Mausrad ändern."));
        panel.setPrefWidth(PREVIEW_SIZE + 40);
        HBox content = new HBox(16, canvas, panel);
        content.setAlignment(Pos.TOP_LEFT);
        content.setPadding(new Insets(12));

        getDialogPane().setContent(content);
        getDialogPane().getButtonTypes().addAll(ButtonType.OK, ButtonType.CANCEL);
        setResultConverter(button -> button == ButtonType.OK
                ? Portrait.fromPixels(initial.personId(), initial.file(), left, top, side, w, h)
                : null);
        update();
    }

    // --- Maus -------------------------------------------------------------------

    private void onPress(MouseEvent e) {
        double x = e.getX() / scale;
        double y = e.getY() / scale;
        if (x < left || x > left + side || y < top || y > top + side) {
            // Klick außerhalb: Ausschnitt dorthin legen und gleich weiterziehen lassen
            moveTo(x - side / 2, y - side / 2);
        }
        dragOffsetX = x - left;
        dragOffsetY = y - top;
    }

    private void onDrag(MouseEvent e) {
        moveTo(e.getX() / scale - dragOffsetX, e.getY() / scale - dragOffsetY);
    }

    private void onScroll(ScrollEvent e) {
        if (e.getDeltaY() != 0) {
            resize(side * (e.getDeltaY() > 0 ? 1.1 : 1 / 1.1));
        }
    }

    // --- Ausschnitt ---------------------------------------------------------------

    private void moveTo(double newLeft, double newTop) {
        left = newLeft;
        top = newTop;
        update();
    }

    /** Ändert die Größe; der Mittelpunkt bleibt (soweit möglich) erhalten. */
    private void resize(double newSide) {
        double clamped = Math.max(minSide, Math.min(maxSide, newSide));
        left += (side - clamped) / 2;
        top += (side - clamped) / 2;
        side = clamped;
        update();
    }

    /** Hält den Ausschnitt im Bild und zeichnet Rahmen, Abdunklung und Vorschau neu. */
    private void update() {
        left = Math.max(0, Math.min(image.getWidth() - side, left));
        top = Math.max(0, Math.min(image.getHeight() - side, top));
        sizeSlider.setValue(side);

        frame.setX(left * scale);
        frame.setY(top * scale);
        frame.setWidth(side * scale);
        frame.setHeight(side * scale);

        canvas.getChildren().remove(shade);
        shade = Shape.subtract(new Rectangle(image.getWidth() * scale, image.getHeight() * scale),
                new Rectangle(left * scale, top * scale, side * scale, side * scale));
        shade.setFill(Color.rgb(0, 0, 0, 0.5));
        shade.setMouseTransparent(true);
        canvas.getChildren().add(1, shade);

        preview.setViewport(new Rectangle2D(left, top, side, side));
    }
}
