package de.familytreeviewer.ui;

import de.familytreeviewer.model.ChronikDocument;
import de.familytreeviewer.model.ChronikImage;
import javafx.scene.image.Image;

import java.util.HashMap;
import java.util.Map;

/**
 * Lädt Bilder der Chronik; Vorschaubilder werden zwischengespeichert. Bilddateien ändern
 * sich nie (eindeutige Namen), daher muss der Zwischenspeicher nicht geleert werden.
 */
final class ImageCache {

    private final ChronikDocument document;
    private final Map<String, Image> thumbnails = new HashMap<>();

    ImageCache(ChronikDocument document) {
        this.document = document;
    }

    /** Vorschaubild mit der angegebenen Höhe; wird im Hintergrund geladen. */
    Image thumbnail(ChronikImage image, double height) {
        return thumbnails.computeIfAbsent(image.file() + "@" + height,
                key -> new Image(uri(image), 0, height, true, true, true));
    }

    /** Bild in voller Größe (nicht zwischengespeichert). */
    Image full(ChronikImage image) {
        return new Image(uri(image));
    }

    private String uri(ChronikImage image) {
        return document.resolveImage(image).toUri().toString();
    }
}
