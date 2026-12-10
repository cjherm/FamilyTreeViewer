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
 * „Porträt zuschneiden“: ein Ausschnitt im Passbild-Format ({@link Portrait#ASPECT}) wird mit
 * der Maus verschoben (ziehen oder ins Bild klicken) und mit dem Regler bzw. dem Mausrad
 * vergrößert oder verkleinert. Liefert das neue Porträt, oder nichts bei „Abbrechen“.
 */
final class PortraitCropDialog extends Dialog<Portrait> {

    private static final double MAX_VIEW_WIDTH = 640;
    private static final double MAX_VIEW_HEIGHT = 480;
    private static final double PREVIEW_HEIGHT = 150;

    private final Image image;
    private final double scale;
    private final double minHeight;
    private final double maxHeight;

    private final Pane canvas = new Pane();
    private final Rectangle frame = new Rectangle();
    private final ImageView preview;
    private final Slider sizeSlider = new Slider();
    private Shape shade;

    /** Ausschnitt in Pixeln des Bildes; die Breite ergibt sich aus der Höhe. */
    private double left;
    private double top;
    private double height;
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
        this.maxHeight = Portrait.maxHeight(w, h);
        this.minHeight = Portrait.MIN_SIZE * maxHeight;
        double[] rect = initial.pixelRect(w, h);
        left = rect[0];
        top = rect[1];
        height = rect[3];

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

        double previewWidth = PortraitView.width(PREVIEW_HEIGHT);
        preview = new ImageView(image);
        preview.setFitWidth(previewWidth);
        preview.setFitHeight(PREVIEW_HEIGHT);
        preview.setSmooth(true);
        StackPane previewFrame = new StackPane(preview);
        previewFrame.setMaxSize(previewWidth, PREVIEW_HEIGHT);
        Styles.style(previewFrame, "portrait");

        sizeSlider.setMin(minHeight);
        sizeSlider.setMax(maxHeight);
        sizeSlider.setValue(height);
        sizeSlider.setPrefWidth(140);
        sizeSlider.valueProperty().addListener((obs, old, value) -> {
            if (value.doubleValue() != height) {
                resize(value.doubleValue());
            }
        });

        VBox panel = new VBox(8, Styles.bold("Vorschau"), previewFrame,
                new Label("Größe des Ausschnitts:"), sizeSlider,
                Styles.hint("Ausschnitt mit der Maus verschieben oder ins Bild klicken. "
                        + "Größe auch mit dem Mausrad ändern."));
        panel.setPrefWidth(160);
        HBox content = new HBox(16, canvas, panel);
        content.setAlignment(Pos.TOP_LEFT);
        content.setPadding(new Insets(12));

        getDialogPane().setContent(content);
        getDialogPane().getButtonTypes().addAll(ButtonType.OK, ButtonType.CANCEL);
        setResultConverter(button -> button == ButtonType.OK
                ? Portrait.fromPixels(initial.personId(), initial.file(), left, top, height, w, h)
                : null);
        update();
    }

    private double width() {
        return height * Portrait.ASPECT;
    }

    // --- Maus -------------------------------------------------------------------

    private void onPress(MouseEvent e) {
        double x = e.getX() / scale;
        double y = e.getY() / scale;
        if (x < left || x > left + width() || y < top || y > top + height) {
            // Klick außerhalb: Ausschnitt dorthin legen und gleich weiterziehen lassen
            moveTo(x - width() / 2, y - height / 2);
        }
        dragOffsetX = x - left;
        dragOffsetY = y - top;
    }

    private void onDrag(MouseEvent e) {
        moveTo(e.getX() / scale - dragOffsetX, e.getY() / scale - dragOffsetY);
    }

    private void onScroll(ScrollEvent e) {
        if (e.getDeltaY() != 0) {
            resize(height * (e.getDeltaY() > 0 ? 1.1 : 1 / 1.1));
        }
    }

    // --- Ausschnitt ---------------------------------------------------------------

    private void moveTo(double newLeft, double newTop) {
        left = newLeft;
        top = newTop;
        update();
    }

    /** Ändert die Größe; der Mittelpunkt bleibt (soweit möglich) erhalten. */
    private void resize(double newHeight) {
        double clamped = Math.max(minHeight, Math.min(maxHeight, newHeight));
        left += (height - clamped) * Portrait.ASPECT / 2;
        top += (height - clamped) / 2;
        height = clamped;
        update();
    }

    /** Hält den Ausschnitt im Bild und zeichnet Rahmen, Abdunklung und Vorschau neu. */
    private void update() {
        double width = width();
        left = Math.max(0, Math.min(image.getWidth() - width, left));
        top = Math.max(0, Math.min(image.getHeight() - height, top));
        sizeSlider.setValue(height);

        frame.setX(left * scale);
        frame.setY(top * scale);
        frame.setWidth(width * scale);
        frame.setHeight(height * scale);

        canvas.getChildren().remove(shade);
        shade = Shape.subtract(new Rectangle(image.getWidth() * scale, image.getHeight() * scale),
                new Rectangle(left * scale, top * scale, width * scale, height * scale));
        shade.setFill(Color.rgb(0, 0, 0, 0.5));
        shade.setMouseTransparent(true);
        canvas.getChildren().add(1, shade);

        preview.setViewport(new Rectangle2D(left, top, width, height));
    }
}
