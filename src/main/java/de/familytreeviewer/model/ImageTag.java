package de.familytreeviewer.model;

/**
 * Verknüpfung einer Person mit einem Bild, optional an einer Stelle im Bild.
 *
 * @param personId GEDCOM-Kennung der Person, z. B. {@code @I3@}
 * @param x        waagerechte Position relativ zur Bildbreite (0 = links, 1 = rechts),
 *                 oder {@code null}, wenn keine Stelle markiert ist
 * @param y        senkrechte Position relativ zur Bildhöhe (0 = oben, 1 = unten), oder {@code null}
 */
public record ImageTag(String personId, Double x, Double y) {

    public ImageTag {
        if ((x == null) != (y == null)) {
            throw new IllegalArgumentException("x und y müssen beide gesetzt oder beide leer sein");
        }
        if (x != null) {
            x = clamp(x);
            y = clamp(y);
        }
    }

    /** Verknüpfung ohne markierte Stelle. */
    public static ImageTag withoutPosition(String personId) {
        return new ImageTag(personId, null, null);
    }

    /** {@code true}, wenn eine Stelle im Bild markiert ist. */
    public boolean isPositioned() {
        return x != null;
    }

    private static double clamp(double value) {
        return Math.max(0, Math.min(1, value));
    }
}
