package cjherm.familytreeviewer.ui;

import cjherm.familytreeviewer.model.ChronikImage;
import cjherm.familytreeviewer.model.Person;
import javafx.geometry.Pos;
import javafx.scene.Cursor;
import javafx.scene.Node;
import javafx.scene.control.ContextMenu;
import javafx.scene.control.MenuItem;
import javafx.scene.control.ScrollPane;
import javafx.scene.control.Tooltip;
import javafx.scene.image.ImageView;
import javafx.scene.input.MouseButton;
import javafx.scene.layout.FlowPane;
import javafx.scene.layout.StackPane;

import java.util.List;

/**
 * "Medien" section of the person view: all images, audio and video files on which the person
 * is tagged or with which they are linked. Images appear as thumbnails, audio and video as a
 * tile with a symbol; a click opens the medium. The thumbnails are laid out in rows, as many
 * side by side as fit; from {@link #MAX_ROWS} rows on, the section scrolls vertically.
 */
final class MediaSection {

    private static final double THUMB_HEIGHT = 72;
    private static final double GAP = 8;
    private static final int MAX_ROWS = 3;
    /** Frame of the thumbnail (1 px border from {@code .thumbnail-frame}, top and bottom). */
    private static final double FRAME_EXTRA = 2;

    private final PersonView.ImageSupport images;

    MediaSection(PersonView.ImageSupport images) {
        this.images = images;
    }

    /** Content of the section for the person. */
    Node content(Person person) {
        List<ChronikImage> list = images.imagesOf(person);
        if (list.isEmpty()) {
            return Styles.placeholder("Keine Medien verknüpft. "
                    + "Bilder, Audio und Videos lassen sich über „Bearbeiten“ hinzufügen.");
        }
        FlowPane thumbs = new FlowPane(GAP, GAP);
        thumbs.setAlignment(Pos.TOP_LEFT);
        for (int i = 0; i < list.size(); i++) {
            thumbs.getChildren().add(thumbnail(person, list, i));
        }
        ScrollPane scroll = new ScrollPane(thumbs);
        scroll.setFitToWidth(true);
        scroll.setHbarPolicy(ScrollPane.ScrollBarPolicy.NEVER);
        scroll.setVbarPolicy(ScrollPane.ScrollBarPolicy.AS_NEEDED);
        Styles.style(scroll, "media-scroll");
        // as high as the rows, at most MAX_ROWS; scroll beyond that
        double maxHeight = MAX_ROWS * (THUMB_HEIGHT + FRAME_EXTRA) + (MAX_ROWS - 1) * GAP;
        thumbs.heightProperty().addListener((obs, old, height) ->
                scroll.setPrefViewportHeight(Math.min(height.doubleValue(), maxHeight)));
        scroll.setPrefViewportHeight(THUMB_HEIGHT + FRAME_EXTRA);
        return scroll;
    }

    private StackPane thumbnail(Person person, List<ChronikImage> list, int index) {
        ChronikImage image = list.get(index);
        StackPane frame;
        if (image.isImage()) {
            ImageView view = new ImageView(images.thumbnail(image, THUMB_HEIGHT));
            view.setFitHeight(THUMB_HEIGHT);
            view.setPreserveRatio(true);
            frame = new StackPane(view);
        } else {
            frame = new StackPane(MediaTiles.tile(image, THUMB_HEIGHT * 1.3, THUMB_HEIGHT, true));
        }
        frame.setMinHeight(THUMB_HEIGHT);
        Styles.style(frame, "thumbnail-frame");
        frame.setCursor(Cursor.HAND);
        frame.setOnMouseClicked(e -> {
            if (e.getButton() == MouseButton.PRIMARY) {
                images.open(list, index);
            }
        });
        if (!image.isImage()) {
            Tooltip.install(frame, new Tooltip(MediaTiles.typeName(image.type()) + ": " + MediaTiles.title(image)
                    + "\nKlicken zum Abspielen und Verknüpfen von Personen"));
            return frame;
        }
        Tooltip.install(frame, new Tooltip(MediaTiles.title(image)
                + "\nKlicken zum Ansehen und Markieren\nRechtsklick: als Porträt verwenden"));
        MenuItem portrait = new MenuItem("Als Porträt verwenden …");
        portrait.setOnAction(e -> images.usePortrait(person, image));
        ContextMenu menu = new ContextMenu(portrait);
        frame.setOnContextMenuRequested(e -> menu.show(frame, e.getScreenX(), e.getScreenY()));
        return frame;
    }
}
