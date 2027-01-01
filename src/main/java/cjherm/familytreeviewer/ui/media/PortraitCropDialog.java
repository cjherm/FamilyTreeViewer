package cjherm.familytreeviewer.ui.media;

import cjherm.familytreeviewer.model.Portrait;
import cjherm.familytreeviewer.texts.Texts;
import cjherm.familytreeviewer.ui.common.Dialogs;
import cjherm.familytreeviewer.ui.common.Styles;
import cjherm.familytreeviewer.ui.help.Help;
import cjherm.familytreeviewer.ui.person.PortraitView;
import javafx.geometry.Insets;
import javafx.geometry.Pos;
import javafx.geometry.Rectangle2D;
import javafx.scene.Cursor;
import javafx.scene.control.ButtonBar;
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
 * "Crop portrait": a crop in passport format ({@link Portrait#ASPECT}) is moved with the
 * mouse (drag or click into the image) and enlarged or reduced with the slider or the mouse
 * wheel. Returns the new portrait, or nothing on "Cancel".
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

    /** Crop in image pixels; the width follows from the height. */
    private double left;
    private double top;
    private double height;
    private double dragOffsetX;
    private double dragOffsetY;

    /**
     * @param image   the fully loaded image
     * @param initial initial crop (also determines person and image file of the result)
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
        setTitle(Texts.get("portraitCrop.title"));
        setHeaderText(Texts.get("portraitCrop.header", personName));
        Dialogs.bookHeader(this, Help.button("portrait-crop"));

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

        VBox panel = new VBox(8, Styles.bold(Texts.get("portraitCrop.preview")), previewFrame,
                new Label(Texts.get("portraitCrop.size")), sizeSlider,
                Styles.hint(Texts.get("portraitCrop.hint")));
        panel.setPrefWidth(160);
        HBox content = new HBox(16, canvas, panel);
        content.setAlignment(Pos.TOP_LEFT);
        content.setPadding(new Insets(12));

        getDialogPane().setContent(content);
        ButtonType apply = Dialogs.button(Texts.get("portraitCrop.apply"), ButtonBar.ButtonData.OK_DONE);
        getDialogPane().getButtonTypes().addAll(apply, Dialogs.cancelButton());
        setResultConverter(button -> button == apply
                ? Portrait.fromPixels(initial.personId(), initial.file(), left, top, height, w, h)
                : null);
        update();
    }

    private double width() {
        return height * Portrait.ASPECT;
    }

    // --- Mouse -------------------------------------------------------------------

    private void onPress(MouseEvent e) {
        double x = e.getX() / scale;
        double y = e.getY() / scale;
        if (x < left || x > left + width() || y < top || y > top + height) {
            // click outside: put the crop there and let the user keep dragging right away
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

    // --- Crop ---------------------------------------------------------------

    private void moveTo(double newLeft, double newTop) {
        left = newLeft;
        top = newTop;
        update();
    }

    /** Changes the size; the centre is kept (as far as possible). */
    private void resize(double newHeight) {
        double clamped = Math.max(minHeight, Math.min(maxHeight, newHeight));
        left += (height - clamped) * Portrait.ASPECT / 2;
        top += (height - clamped) / 2;
        height = clamped;
        update();
    }

    /** Keeps the crop inside the image and redraws frame, dimming and preview. */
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
