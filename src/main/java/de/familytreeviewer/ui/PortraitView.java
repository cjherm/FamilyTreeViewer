package de.familytreeviewer.ui;

import de.familytreeviewer.model.Portrait;
import javafx.geometry.Rectangle2D;
import javafx.scene.image.Image;
import javafx.scene.image.ImageView;
import javafx.scene.layout.StackPane;
import javafx.scene.shape.SVGPath;

/**
 * Quadratisches Porträt einer Person. Ohne Porträt wird eine neutrale Silhouette gezeigt,
 * damit das Layout gleich bleibt.
 */
final class PortraitView extends StackPane {

    /** Umriss einer Person (24 × 24), wird auf die Größe skaliert. */
    private static final String SILHOUETTE = "M12 12c2.7 0 4.8-2.2 4.8-4.8S14.7 2.4 12 2.4 7.2 4.6 7.2 7.2 "
            + "9.3 12 12 12zm0 2.4c-3.2 0-9.6 1.6-9.6 4.8v2.4h19.2v-2.4c0-3.2-6.4-4.8-9.6-4.8z";

    /**
     * @param image    das Bild, aus dem der Ausschnitt stammt (darf noch laden), oder {@code null}
     * @param portrait der Ausschnitt, oder {@code null} für die Silhouette
     * @param size     Seitenlänge in Pixeln
     */
    PortraitView(Image image, Portrait portrait, double size) {
        setMinSize(size, size);
        setPrefSize(size, size);
        setMaxSize(size, size);
        Styles.style(this, "portrait");
        if (image == null || portrait == null) {
            SVGPath silhouette = new SVGPath();
            silhouette.setContent(SILHOUETTE);
            silhouette.setScaleX(size / 40);
            silhouette.setScaleY(size / 40);
            Styles.style(silhouette, "portrait-silhouette");
            getChildren().add(silhouette);
            return;
        }
        ImageView view = new ImageView(image);
        view.setFitWidth(size);
        view.setFitHeight(size);
        view.setSmooth(true);
        view.setVisible(false); // erst zeigen, wenn der Ausschnitt gesetzt ist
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
    }

    private static void fit(ImageView view, Image image, Portrait portrait) {
        if (image.isError() || image.getWidth() <= 0) {
            return;
        }
        double[] square = portrait.pixelSquare(image.getWidth(), image.getHeight());
        view.setViewport(new Rectangle2D(square[0], square[1], square[2], square[2]));
        view.setVisible(true);
    }
}
