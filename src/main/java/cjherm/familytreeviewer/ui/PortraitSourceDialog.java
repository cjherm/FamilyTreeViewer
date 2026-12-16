package cjherm.familytreeviewer.ui;

import cjherm.familytreeviewer.model.ChronikImage;
import cjherm.familytreeviewer.texts.Texts;
import javafx.geometry.Insets;
import javafx.geometry.Pos;
import javafx.scene.Cursor;
import javafx.scene.Node;
import javafx.scene.control.ButtonBar;
import javafx.scene.control.ButtonType;
import javafx.scene.control.Dialog;
import javafx.scene.control.ScrollPane;
import javafx.scene.control.Tooltip;
import javafx.scene.image.Image;
import javafx.scene.image.ImageView;
import javafx.scene.layout.FlowPane;
import javafx.scene.layout.StackPane;
import javafx.scene.layout.VBox;
import javafx.stage.Window;

import java.util.List;
import java.util.function.Function;

/**
 * "Porträt wählen": shows all images of the chronik (the person's first) for selection,
 * plus "Neues Foto von der Festplatte …" and "Kein Porträt".
 */
final class PortraitSourceDialog extends Dialog<PortraitSourceDialog.Choice> {

    /** What was chosen. */
    sealed interface Choice {
    }

    /** An existing image of the chronik. */
    record Existing(ChronikImage image) implements Choice {
    }

    /** A new photo from disk (chosen afterwards). */
    record FromDisk() implements Choice {
    }

    /** Remove the portrait. */
    record Remove() implements Choice {
    }

    private static final double THUMB_HEIGHT = 90;

    /**
     * @param ownImages    images the person is linked to
     * @param otherImages  all other images of the chronik
     * @param currentFile  image of the current portrait (highlighted), or {@code null}
     * @param thumbnails   supplies thumbnails at the given height
     */
    PortraitSourceDialog(Window owner, String personName, List<ChronikImage> ownImages,
                         List<ChronikImage> otherImages, String currentFile,
                         Function<ChronikImage, Image> thumbnails) {
        initOwner(owner);
        setTitle(Texts.get("portraitSource.title"));
        setHeaderText(Texts.get("portraitSource.header", personName));
        setResizable(true);

        VBox content = new VBox(10);
        content.setPadding(new Insets(12));
        if (ownImages.isEmpty() && otherImages.isEmpty()) {
            content.getChildren().add(Styles.placeholder(Texts.get("portraitSource.noImages")));
        }
        if (!ownImages.isEmpty()) {
            content.getChildren().addAll(Styles.bold(Texts.get("portraitSource.ownImages", personName)),
                    tiles(ownImages, currentFile, thumbnails));
        }
        if (!otherImages.isEmpty()) {
            content.getChildren().addAll(Styles.bold(Texts.get("portraitSource.otherImages")),
                    tiles(otherImages, currentFile, thumbnails));
        }
        content.getChildren().add(Styles.hint(Texts.get("portraitSource.hint")));

        ScrollPane scroll = new ScrollPane(content);
        scroll.setFitToWidth(true);
        scroll.setPrefViewportHeight(360);
        getDialogPane().setContent(scroll);
        getDialogPane().setPrefWidth(620);

        ButtonType fromDisk = Dialogs.button(Texts.get("portraitSource.fromDisk"), ButtonBar.ButtonData.LEFT);
        ButtonType remove = Dialogs.button(Texts.get("portraitSource.none"), ButtonBar.ButtonData.LEFT);
        getDialogPane().getButtonTypes().add(fromDisk);
        if (currentFile != null) {
            getDialogPane().getButtonTypes().add(remove);
        }
        getDialogPane().getButtonTypes().add(Dialogs.cancelButton());
        setResultConverter(button -> {
            if (button == fromDisk) {
                return new FromDisk();
            }
            return button == remove ? new Remove() : null;
        });
    }

    private Node tiles(List<ChronikImage> images, String currentFile,
                       Function<ChronikImage, Image> thumbnails) {
        FlowPane pane = new FlowPane(8, 8);
        pane.setAlignment(Pos.TOP_LEFT);
        for (ChronikImage image : images) {
            ImageView view = new ImageView(thumbnails.apply(image));
            view.setFitHeight(THUMB_HEIGHT);
            view.setPreserveRatio(true);
            StackPane frame = new StackPane(view);
            frame.setMinHeight(THUMB_HEIGHT);
            Styles.style(frame, "thumbnail-frame");
            if (image.file().equals(currentFile)) {
                Styles.style(frame, "current");
            }
            frame.setCursor(Cursor.HAND);
            Tooltip.install(frame, new Tooltip(image.title() != null ? image.title() : Texts.get("media.untitled")));
            frame.setOnMouseClicked(e -> {
                setResult(new Existing(image));
                close();
            });
            pane.getChildren().add(frame);
        }
        return pane;
    }
}
