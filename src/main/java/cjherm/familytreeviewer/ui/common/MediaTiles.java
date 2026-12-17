package cjherm.familytreeviewer.ui.common;

import cjherm.familytreeviewer.model.MediaItem;
import cjherm.familytreeviewer.model.MediaType;
import cjherm.familytreeviewer.texts.Texts;
import cjherm.familytreeviewer.ui.common.Styles;
import javafx.geometry.Insets;
import javafx.geometry.Pos;
import javafx.scene.Node;
import javafx.scene.control.Label;
import javafx.scene.layout.VBox;

/** Tiles for audio and video files (instead of a thumbnail): symbol and title. */
public final class MediaTiles {

    private MediaTiles() {
    }

    /** Symbol of the media type: ♪ for audio, ▶ for video. */
    public static String symbol(MediaType type) {
        return switch (type) {
            case AUDIO -> "♪";
            case VIDEO -> "▶";
            case IMAGE -> "▣";
        };
    }

    /** "Audio" / "Video" / "Bild". */
    public static String typeName(MediaType type) {
        return switch (type) {
            case AUDIO -> Texts.get("mediaType.audio");
            case VIDEO -> Texts.get("mediaType.video");
            case IMAGE -> Texts.get("mediaType.image");
        };
    }

    /** Title of the medium, or "ohne Titel". */
    public static String title(MediaItem item) {
        return item.title() != null ? item.title() : Texts.get("media.untitled");
    }

    /**
     * Tile with a large symbol and (if high enough) the title below it.
     *
     * @param showTitle show the title in the tile (in the overview it is already below)
     */
    public static Node tile(MediaItem item, double width, double height, boolean showTitle) {
        Label symbol = Styles.style(new Label(symbol(item.type())), "media-symbol");
        symbol.setStyle("-fx-font-size: " + Math.round(height * 0.38) + "px;");
        VBox box = new VBox(2, symbol);
        if (showTitle) {
            Label title = Styles.style(new Label(title(item)), "media-tile-title");
            title.setWrapText(true);
            title.setMaxWidth(width - 8);
            title.setMaxHeight(height * 0.45);
            title.setAlignment(Pos.CENTER);
            box.getChildren().add(title);
        }
        box.setAlignment(Pos.CENTER);
        box.setPadding(new Insets(4));
        box.setMinSize(width, height);
        box.setPrefSize(width, height);
        box.setMaxSize(width, height);
        Styles.style(box, "media-tile");
        return box;
    }
}
