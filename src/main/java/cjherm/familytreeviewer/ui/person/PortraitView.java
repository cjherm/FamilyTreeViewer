package cjherm.familytreeviewer.ui.person;

import cjherm.familytreeviewer.model.Portrait;
import cjherm.familytreeviewer.ui.common.Styles;
import javafx.geometry.Rectangle2D;
import javafx.scene.image.Image;
import javafx.scene.image.ImageView;
import javafx.scene.layout.StackPane;
import javafx.scene.shape.SVGPath;

/**
 * Portrait of a person in passport format ({@link Portrait#ASPECT}). Without a portrait a
 * neutral silhouette is shown, so the layout stays the same.
 */
public final class PortraitView extends StackPane {

    /** Outline of a person (24 × 24), scaled to the size. */
    private static final String SILHOUETTE = "M12 12c2.7 0 4.8-2.2 4.8-4.8S14.7 2.4 12 2.4 7.2 4.6 7.2 7.2 "
            + "9.3 12 12 12zm0 2.4c-3.2 0-9.6 1.6-9.6 4.8v2.4h19.2v-2.4c0-3.2-6.4-4.8-9.6-4.8z";

    /**
     * @param image    the image the crop comes from (may still be loading), or {@code null}
     * @param portrait the crop, or {@code null} for the silhouette
     * @param height   height in pixels; the width follows from the passport format
     */
    public PortraitView(Image image, Portrait portrait, double height) {
        double width = width(height);
        setMinSize(width, height);
        setPrefSize(width, height);
        setMaxSize(width, height);
        Styles.style(this, "portrait");
        if (image == null || portrait == null || image.isError()) {
            getChildren().add(silhouette(width));
            return;
        }
        ImageView view = new ImageView(image);
        view.setFitWidth(width);
        view.setFitHeight(height);
        view.setSmooth(true);
        view.setVisible(false); // only show once the crop is set
        getChildren().add(view);
        if (image.getProgress() >= 1) {
            fit(view, image, portrait);
        } else {
            image.progressProperty().addListener((obs, old, progress) -> {
                if (progress.doubleValue() >= 1) {
                    fit(view, image, portrait);
                }
            });
        }
        // the image's file is missing (or broken): the silhouette instead of an empty frame
        image.errorProperty().addListener((obs, old, error) -> {
            if (error) {
                getChildren().setAll(silhouette(width));
            }
        });
    }

    private static SVGPath silhouette(double width) {
        SVGPath silhouette = new SVGPath();
        silhouette.setContent(SILHOUETTE);
        silhouette.setScaleX(width / 36);
        silhouette.setScaleY(width / 36);
        Styles.style(silhouette, "portrait-silhouette");
        return silhouette;
    }

    /** Width of a portrait of the given height. */
    public static double width(double height) {
        return Math.round(height * Portrait.ASPECT);
    }

    private static void fit(ImageView view, Image image, Portrait portrait) {
        if (image.isError() || image.getWidth() <= 0) {
            return;
        }
        double[] rect = portrait.pixelRect(image.getWidth(), image.getHeight());
        view.setViewport(new Rectangle2D(rect[0], rect[1], rect[2], rect[3]));
        view.setVisible(true);
    }
}
