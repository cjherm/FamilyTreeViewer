package de.familytreeviewer.model;

import java.util.Objects;

/**
 * Porträt einer Person: ein quadratischer Ausschnitt aus einem Bild der Chronik.
 * Alle Angaben sind relativ, damit sie unabhängig von der Auflösung des Bildes gelten.
 *
 * @param personId GEDCOM-Kennung der Person, z. B. {@code @I3@}
 * @param file     Pfad des Bildes innerhalb der Chronik (siehe {@link ChronikImage#file()})
 * @param x        Mittelpunkt des Ausschnitts relativ zur Bildbreite (0..1)
 * @param y        Mittelpunkt des Ausschnitts relativ zur Bildhöhe (0..1)
 * @param size     Seitenlänge relativ zur kürzeren Bildseite ({@link #MIN_SIZE}..1)
 */
public record Portrait(String personId, String file, double x, double y, double size) {

    /** Kleinster erlaubter Ausschnitt (relativ zur kürzeren Bildseite). */
    public static final double MIN_SIZE = 0.05;

    public Portrait {
        Objects.requireNonNull(personId);
        Objects.requireNonNull(file);
        x = clamp(x, 0, 1);
        y = clamp(y, 0, 1);
        size = clamp(size, MIN_SIZE, 1);
    }

    /**
     * Ausschnitt in Pixeln für ein Bild der angegebenen Größe; liegt immer vollständig im Bild.
     *
     * @return {@code {links, oben, Seitenlänge}}
     */
    public double[] pixelSquare(double imageWidth, double imageHeight) {
        double side = size * Math.min(imageWidth, imageHeight);
        double left = clamp(x * imageWidth - side / 2, 0, imageWidth - side);
        double top = clamp(y * imageHeight - side / 2, 0, imageHeight - side);
        return new double[] {left, top, side};
    }

    /** Porträt aus einem Ausschnitt in Pixeln (Gegenstück zu {@link #pixelSquare}). */
    public static Portrait fromPixels(String personId, String file, double left, double top, double side,
                                      double imageWidth, double imageHeight) {
        return new Portrait(personId, file, (left + side / 2) / imageWidth, (top + side / 2) / imageHeight,
                side / Math.min(imageWidth, imageHeight));
    }

    private static double clamp(double value, double min, double max) {
        return Double.isFinite(value) ? Math.max(min, Math.min(max, value)) : min;
    }
}
