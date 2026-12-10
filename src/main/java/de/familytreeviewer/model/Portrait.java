package de.familytreeviewer.model;

import java.util.Objects;

/**
 * Porträt einer Person: ein Ausschnitt im Passbild-Format (35 × 45 mm, siehe {@link #ASPECT})
 * aus einem Bild der Chronik. Alle Angaben sind relativ, damit sie unabhängig von der
 * Auflösung des Bildes gelten.
 *
 * @param personId GEDCOM-Kennung der Person, z. B. {@code @I3@}
 * @param file     Pfad des Bildes innerhalb der Chronik (siehe {@link ChronikImage#file()})
 * @param x        Mittelpunkt des Ausschnitts relativ zur Bildbreite (0..1)
 * @param y        Mittelpunkt des Ausschnitts relativ zur Bildhöhe (0..1)
 * @param size     Höhe des Ausschnitts relativ zur größtmöglichen Höhe im Bild ({@link #MIN_SIZE}..1)
 */
public record Portrait(String personId, String file, double x, double y, double size) {

    /** Seitenverhältnis Breite : Höhe eines Passbilds (35 × 45 mm). */
    public static final double ASPECT = 35.0 / 45.0;
    /** Kleinster erlaubter Ausschnitt (relativ zur größtmöglichen Höhe). */
    public static final double MIN_SIZE = 0.05;

    public Portrait {
        Objects.requireNonNull(personId);
        Objects.requireNonNull(file);
        x = clamp(x, 0, 1);
        y = clamp(y, 0, 1);
        size = clamp(size, MIN_SIZE, 1);
    }

    /** Größtmögliche Höhe eines Ausschnitts im Passbild-Format für ein Bild dieser Größe. */
    public static double maxHeight(double imageWidth, double imageHeight) {
        return Math.min(imageHeight, imageWidth / ASPECT);
    }

    /**
     * Ausschnitt in Pixeln für ein Bild der angegebenen Größe; liegt immer vollständig im Bild.
     *
     * @return {@code {links, oben, Breite, Höhe}}
     */
    public double[] pixelRect(double imageWidth, double imageHeight) {
        double height = size * maxHeight(imageWidth, imageHeight);
        double width = height * ASPECT;
        double left = clamp(x * imageWidth - width / 2, 0, imageWidth - width);
        double top = clamp(y * imageHeight - height / 2, 0, imageHeight - height);
        return new double[] {left, top, width, height};
    }

    /** Porträt aus einem Ausschnitt in Pixeln (Gegenstück zu {@link #pixelRect}). */
    public static Portrait fromPixels(String personId, String file, double left, double top, double height,
                                      double imageWidth, double imageHeight) {
        double width = height * ASPECT;
        return new Portrait(personId, file, (left + width / 2) / imageWidth, (top + height / 2) / imageHeight,
                height / maxHeight(imageWidth, imageHeight));
    }

    private static double clamp(double value, double min, double max) {
        return Double.isFinite(value) ? Math.max(min, Math.min(max, value)) : min;
    }
}
