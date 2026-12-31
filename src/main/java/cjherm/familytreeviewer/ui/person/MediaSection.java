package cjherm.familytreeviewer.ui.person;

import cjherm.familytreeviewer.model.MediaItem;
import cjherm.familytreeviewer.model.Person;
import cjherm.familytreeviewer.texts.Texts;
import cjherm.familytreeviewer.ui.common.MediaTiles;
import cjherm.familytreeviewer.ui.common.Pictures;
import cjherm.familytreeviewer.ui.common.Styles;
import cjherm.familytreeviewer.ui.format.MediaFormat;
import cjherm.familytreeviewer.ui.person.PersonView;
import javafx.geometry.Pos;
import javafx.scene.Cursor;
import javafx.scene.Node;
import javafx.scene.control.ContextMenu;
import javafx.scene.control.MenuItem;
import javafx.scene.control.ScrollPane;
import javafx.scene.control.Tooltip;
import javafx.scene.image.Image;
import javafx.scene.image.ImageView;
import javafx.scene.input.MouseButton;
import javafx.scene.layout.FlowPane;
import javafx.scene.layout.StackPane;

import java.util.List;

/**
 * "Media" section of the person view: all images, audio and video files on which the person
 * is tagged or with which they are linked. Images appear as thumbnails, audio and video as a
 * tile with a symbol; a click opens the medium. The thumbnails are laid out in rows, as many
 * side by side as fit; from {@link #MAX_ROWS} rows on, the section scrolls vertically.
 */
public final class MediaSection {

    private static final double THUMB_HEIGHT = 72;
    private static final double GAP = 8;
    private static final int MAX_ROWS = 3;
    private static final double TOOLTIP_WIDTH = 380;
    /** Frame of the thumbnail (1 px border and 3 px padding from {@code .person-view .thumbnail-frame}, top and bottom). */
    private static final double FRAME_EXTRA = 8;

    private final PersonView.MediaSupport images;

    public MediaSection(PersonView.MediaSupport images) {
        this.images = images;
    }

    /** Content of the section for the person, or {@code null} without media (the section is left out). */
    public Node content(Person person) {
        List<MediaItem> list = images.mediaOf(person);
        if (list.isEmpty()) {
            return null;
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

    private static Tooltip tooltip(String text) {
        Tooltip tooltip = new Tooltip(text);
        tooltip.setWrapText(true);
        tooltip.setMaxWidth(TOOLTIP_WIDTH);
        return tooltip;
    }

    private static String titleAndDetails(MediaItem item) {
        String details = MediaFormat.shortDetails(item);
        return details == null ? MediaTiles.title(item) : MediaTiles.title(item) + "\n" + details;
    }

    private StackPane thumbnail(Person person, List<MediaItem> list, int index) {
        MediaItem image = list.get(index);
        StackPane frame;
        if (image.isImage()) {
            Image thumbnail = images.thumbnail(image, THUMB_HEIGHT);
            ImageView view = new ImageView(thumbnail);
            view.setFitHeight(THUMB_HEIGHT);
            view.setPreserveRatio(true);
            StackPane picture = new StackPane(view);
            Pictures.onError(thumbnail, () -> picture.getChildren()
                    .setAll(MediaTiles.tile(image, THUMB_HEIGHT * 1.3, THUMB_HEIGHT, true)));
            frame = picture;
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
            Tooltip.install(frame, tooltip(Texts.get("media.playTooltip", MediaTiles.typeName(image.type()),
                    titleAndDetails(image))));
            return frame;
        }
        Tooltip.install(frame, tooltip(Texts.get("media.imageTooltip", titleAndDetails(image))));
        MenuItem portrait = new MenuItem(Texts.get("portrait.use"));
        portrait.setOnAction(e -> images.usePortrait(person, image));
        ContextMenu menu = new ContextMenu(portrait);
        frame.setOnContextMenuRequested(e -> menu.show(frame, e.getScreenX(), e.getScreenY()));
        return frame;
    }
}
