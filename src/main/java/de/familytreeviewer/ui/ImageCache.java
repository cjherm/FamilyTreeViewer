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
    private static final double PORTRAIT_SOURCE_SIZE = 1600;

    private final Map<String, Image> thumbnails = new HashMap<>();
    private final Map<String, Image> portraitSources = new HashMap<>();

    ImageCache(ChronikDocument document) {
        this.document = document;
    }

    /** Vorschaubild mit der angegebenen Höhe; wird im Hintergrund geladen. */
    Image thumbnail(ChronikImage image, double height) {
        return thumbnails.computeIfAbsent(image.file() + "@" + height,
                key -> new Image(uri(image), 0, height, true, true, true));
    }

    /**
     * Bild in mittlerer Auflösung als Quelle für Porträt-Ausschnitte (zwischengespeichert,
     * wird im Hintergrund geladen). Hoch genug, damit auch kleine Ausschnitte scharf bleiben.
     */
    Image portraitSource(ChronikImage image) {
        return portraitSources.computeIfAbsent(image.file(),
                key -> new Image(uri(image), PORTRAIT_SOURCE_SIZE, PORTRAIT_SOURCE_SIZE, true, true, true));
    }

    /** Bild in voller Größe (nicht zwischengespeichert). */
    Image full(ChronikImage image) {
        return new Image(uri(image));
    }

    private String uri(ChronikImage image) {
        return document.resolveImage(image).toUri().toString();
    }
}
