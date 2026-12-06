package de.familytreeviewer.model;

import java.util.ArrayList;
import java.util.Collections;
import java.util.List;
import java.util.Objects;

/**
 * Zusätzliche Angaben einer Chronik, die GEDCOM nicht abbilden kann
 * (gespeichert in {@code chronik.xml}): Bilder mit ihren Personen-Markierungen.
 * Personen werden über ihre GEDCOM-Kennung (z. B. {@code @I3@}) verknüpft.
 */
public final class ChronikData {

    /** Aktuelle Version des XML-Formats. */
    public static final int FORMAT_VERSION = 1;

    private final List<ChronikImage> images = new ArrayList<>();

    /** {@code true}, wenn es keine zusätzlichen Angaben gibt. */
    public boolean isEmpty() {
        return images.isEmpty();
    }

    /** Alle Bilder in der Reihenfolge, in der sie hinzugefügt wurden. */
    public List<ChronikImage> getImages() {
        return Collections.unmodifiableList(images);
    }

    /** Bild mit diesem Pfad, oder {@code null}. */
    public ChronikImage getImage(String file) {
        return images.stream().filter(i -> i.file().equals(file)).findFirst().orElse(null);
    }

    /** Alle Bilder, auf denen die Person markiert bzw. mit denen sie verknüpft ist. */
    public List<ChronikImage> getImagesOf(String personId) {
        return images.stream().filter(i -> i.shows(personId)).toList();
    }

    public void addImage(ChronikImage image) {
        if (getImage(image.file()) != null) {
            throw new IllegalArgumentException("Bild existiert bereits: " + image.file());
        }
        images.add(image);
    }

    /** Ersetzt das Bild mit demselben Pfad. */
    public void replaceImage(ChronikImage image) {
        for (int i = 0; i < images.size(); i++) {
            if (images.get(i).file().equals(image.file())) {
                images.set(i, image);
                return;
            }
        }
        throw new IllegalArgumentException("Bild nicht gefunden: " + image.file());
    }

    public void removeImage(String file) {
        images.removeIf(i -> i.file().equals(file));
    }

    public void clear() {
        images.clear();
    }

    /** Kopie des aktuellen Stands (für Rückgängig). */
    ChronikData copy() {
        ChronikData copy = new ChronikData();
        copy.images.addAll(images);
        return copy;
    }

    /** Setzt den Inhalt auf den Stand von {@code other}. */
    void restoreFrom(ChronikData other) {
        images.clear();
        images.addAll(other.images);
    }

    @Override
    public boolean equals(Object o) {
        return o instanceof ChronikData other && images.equals(other.images);
    }

    @Override
    public int hashCode() {
        return Objects.hash(images);
    }
}
