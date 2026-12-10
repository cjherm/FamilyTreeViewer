package de.familytreeviewer.ui;

import de.familytreeviewer.model.ChronikImage;
import de.familytreeviewer.model.MediaType;
import javafx.geometry.Insets;
import javafx.geometry.Pos;
import javafx.scene.Node;
import javafx.scene.control.Label;
import javafx.scene.layout.VBox;

/** Kacheln für Audio- und Videodateien (statt eines Vorschaubilds): Symbol und Titel. */
final class MediaTiles {

    private MediaTiles() {
    }

    /** Symbol der Medienart: ♪ für Audio, ▶ für Video. */
    static String symbol(MediaType type) {
        return switch (type) {
            case AUDIO -> "♪";
            case VIDEO -> "▶";
            case IMAGE -> "▣";
        };
    }

    /** „Audio“ / „Video“ / „Bild“. */
    static String typeName(MediaType type) {
        return switch (type) {
            case AUDIO -> "Audio";
            case VIDEO -> "Video";
            case IMAGE -> "Bild";
        };
    }

    /** Titel des Mediums, oder „ohne Titel“. */
    static String title(ChronikImage item) {
        return item.title() != null ? item.title() : "ohne Titel";
    }

    /**
     * Kachel mit großem Symbol und (bei ausreichender Höhe) dem Titel darunter.
     *
     * @param showTitle Titel in der Kachel anzeigen (in der Übersicht steht er schon darunter)
     */
    static Node tile(ChronikImage item, double width, double height, boolean showTitle) {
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
