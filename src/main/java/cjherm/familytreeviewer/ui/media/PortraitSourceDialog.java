package cjherm.familytreeviewer.ui.media;

import cjherm.familytreeviewer.model.MediaItem;
import cjherm.familytreeviewer.texts.Texts;
import cjherm.familytreeviewer.ui.common.Dialogs;
import cjherm.familytreeviewer.ui.common.Pictures;
import cjherm.familytreeviewer.ui.common.Styles;
import cjherm.familytreeviewer.ui.help.Help;
import javafx.geometry.Insets;
import javafx.geometry.Pos;
import javafx.scene.Cursor;
import javafx.scene.Node;
import javafx.scene.control.ButtonBar;
import javafx.scene.control.ButtonType;
import javafx.scene.control.Dialog;
import javafx.scene.control.Label;
import javafx.scene.control.ScrollPane;
import javafx.scene.control.Tooltip;
import javafx.scene.image.Image;
import javafx.scene.image.ImageView;
import javafx.scene.layout.FlowPane;
import javafx.scene.layout.StackPane;
import javafx.scene.layout.VBox;
import javafx.stage.Window;

import java.io.File;
import java.util.List;
import java.util.function.Function;

/**
 * "Choose portrait": shows the images just added in the edit dialog, then all images of the chronicle (the person's
 * first) for selection, plus "New photo from disk" and "No portrait".
 */
final class PortraitSourceDialog extends Dialog<PortraitSourceDialog.Choice> {

    /** What was chosen. */
    sealed interface Choice {
    }

    /** An existing image of the chronicle. */
    record Existing(MediaItem image) implements Choice {
    }

    /** An image added in the edit dialog that is not copied into the chronicle yet. */
    record Added(File file) implements Choice {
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
     * @param otherImages  all other images of the chronicle
     * @param addedImages  images added in the edit dialog, not copied yet
     * @param currentFile  image of the current portrait (highlighted), or {@code null}
     * @param currentAdded the added image the current portrait comes from (highlighted), or {@code null}
     * @param thumbnails   supplies thumbnails at the given height
     */
    PortraitSourceDialog(Window owner, String personName, List<MediaItem> ownImages,
                         List<MediaItem> otherImages, List<File> addedImages, String currentFile, File currentAdded,
                         Function<MediaItem, Image> thumbnails) {
        initOwner(owner);
        setTitle(Texts.get("portraitSource.title"));
        setHeaderText(Texts.get("portraitSource.header", personName));
        Dialogs.bookHeader(this, Help.button("portrait-choose"));
        setResizable(true);

        VBox content = new VBox(10);
        content.setPadding(new Insets(12));
        if (ownImages.isEmpty() && otherImages.isEmpty() && addedImages.isEmpty()) {
            content.getChildren().add(Styles.placeholder(Texts.get("portraitSource.noImages")));
        }
        if (!addedImages.isEmpty()) {
            FlowPane pane = tilePane();
            for (File file : addedImages) {
                // straight from the file: it is only copied into the chronicle when chosen
                Image thumb = new Image(Pictures.url(file.toPath(), 1200), 0, THUMB_HEIGHT * 2, true, true, true);
                pane.getChildren().add(tile(thumb, file.getName(), file.equals(currentAdded), new Added(file)));
            }
            content.getChildren().addAll(Styles.bold(Texts.get("portraitSource.addedImages")), pane);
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
        if (currentFile != null || currentAdded != null) {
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

    private Node tiles(List<MediaItem> images, String currentFile,
                       Function<MediaItem, Image> thumbnails) {
        FlowPane pane = tilePane();
        for (MediaItem image : images) {
            pane.getChildren().add(tile(thumbnails.apply(image),
                    image.title() != null ? image.title() : Texts.get("media.untitled"),
                    image.file().equals(currentFile), new Existing(image)));
        }
        return pane;
    }

    private static FlowPane tilePane() {
        FlowPane pane = new FlowPane(8, 8);
        pane.setAlignment(Pos.TOP_LEFT);
        return pane;
    }

    /** A thumbnail; a click chooses it. */
    private Node tile(Image thumbnail, String title, boolean current, Choice choice) {
        ImageView view = new ImageView(thumbnail);
        view.setFitHeight(THUMB_HEIGHT);
        view.setPreserveRatio(true);
        StackPane frame = new StackPane(view);
        frame.setMinHeight(THUMB_HEIGHT);
        Pictures.onError(thumbnail, () -> {
            Label name = new Label(title);
            name.setWrapText(true);
            name.setMaxWidth(THUMB_HEIGHT);
            frame.setMinWidth(THUMB_HEIGHT);
            frame.getChildren().setAll(name);
        });
        Styles.style(frame, "thumbnail-frame");
        if (current) {
            Styles.style(frame, "current");
        }
        frame.setCursor(Cursor.HAND);
        Tooltip.install(frame, new Tooltip(title));
        frame.setOnMouseClicked(e -> {
            setResult(choice);
            close();
        });
        return frame;
    }
}
