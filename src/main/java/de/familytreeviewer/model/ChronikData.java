package de.familytreeviewer.model;

import java.util.ArrayList;
import java.util.Collection;
import java.util.Collections;
import java.util.LinkedHashMap;
import java.util.List;
import java.util.Map;
import java.util.Objects;

/**
 * Zusätzliche Angaben einer Chronik, die GEDCOM nicht abbilden kann
 * (gespeichert in {@code chronik.xml}): Bilder mit ihren Personen-Markierungen und
 * Porträts (höchstens eines pro Person, immer ein Ausschnitt aus einem der Bilder).
 * Personen werden über ihre GEDCOM-Kennung (z. B. {@code @I3@}) verknüpft.
 */
public final class ChronikData {

    /**
     * Höchste Version des XML-Formats, die gelesen werden kann. Geschrieben wird jeweils die
     * kleinste passende Version, damit Chroniken mit älteren Programmversionen lesbar bleiben.
     */
    public static final int FORMAT_VERSION = 3;
    /** Version mit Audio- oder Videodateien. */
    public static final int FORMAT_VERSION_WITH_MEDIA = 3;
    /** Version mit Porträts (aber nur Bildern). */
    public static final int FORMAT_VERSION_WITH_PORTRAITS = 2;
    /** Version für Chroniken mit Bildern ohne Porträts. */
    public static final int FORMAT_VERSION_WITHOUT_PORTRAITS = 1;

    private final List<ChronikImage> images = new ArrayList<>();
    private final Map<String, Portrait> portraits = new LinkedHashMap<>();

    /** {@code true}, wenn es keine zusätzlichen Angaben gibt. */
    public boolean isEmpty() {
        return images.isEmpty() && portraits.isEmpty();
    }

    // --- Bilder ----------------------------------------------------------------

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

    /** Entfernt das Bild und alle Porträts, die einen Ausschnitt daraus zeigen. */
    public void removeImage(String file) {
        images.removeIf(i -> i.file().equals(file));
        portraits.values().removeIf(p -> p.file().equals(file));
    }

    // --- Porträts ----------------------------------------------------------------

    /** Porträt der Person, oder {@code null}. */
    public Portrait getPortrait(String personId) {
        return portraits.get(personId);
    }

    public Collection<Portrait> getPortraits() {
        return Collections.unmodifiableCollection(portraits.values());
    }

    /**
     * Setzt bzw. ersetzt das Porträt der Person. Das Bild muss zur Chronik gehören; ist die
     * Person noch nicht damit verknüpft, wird sie (ohne Stelle) verknüpft.
     */
    public void setPortrait(Portrait portrait) {
        ChronikImage image = getImage(portrait.file());
        if (image == null || !image.isImage()) {
            throw new IllegalArgumentException("Bild nicht gefunden: " + portrait.file());
        }
        if (!image.shows(portrait.personId())) {
            replaceImage(image.withTag(ImageTag.withoutPosition(portrait.personId())));
        }
        portraits.put(portrait.personId(), portrait);
    }

    public void removePortrait(String personId) {
        portraits.remove(personId);
    }

    // --- Gesamtzustand -----------------------------------------------------------

    public void clear() {
        images.clear();
        portraits.clear();
    }

    /** Kopie des aktuellen Stands (für Rückgängig). */
    ChronikData copy() {
        ChronikData copy = new ChronikData();
        copy.restoreFrom(this);
        return copy;
    }

    /** Setzt den Inhalt auf den Stand von {@code other}. */
    void restoreFrom(ChronikData other) {
        images.clear();
        images.addAll(other.images);
        portraits.clear();
        portraits.putAll(other.portraits);
    }

    @Override
    public boolean equals(Object o) {
        return o instanceof ChronikData other && images.equals(other.images) && portraits.equals(other.portraits);
    }

    @Override
    public int hashCode() {
        return Objects.hash(images, portraits);
    }
}
