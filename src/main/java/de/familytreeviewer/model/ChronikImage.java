package de.familytreeviewer.model;

import java.util.ArrayList;
import java.util.List;

/**
 * Ein Bild der Chronik mit seinen Personen-Markierungen. Unveränderlich; Änderungen
 * erzeugen eine neue Instanz (wichtig für Rückgängig).
 *
 * @param file  Pfad innerhalb der Chronik, z. B. {@code media/3f2a….jpg}; eindeutig
 * @param title optionaler Titel, oder {@code null}
 * @param tags  Markierungen, höchstens eine pro Person
 */
public record ChronikImage(String file, String title, List<ImageTag> tags) {

    public ChronikImage {
        tags = List.copyOf(tags);
    }

    /** {@code true}, wenn die Person auf diesem Bild markiert bzw. verknüpft ist. */
    public boolean shows(String personId) {
        return tags.stream().anyMatch(t -> t.personId().equals(personId));
    }

    public ChronikImage withTitle(String newTitle) {
        return new ChronikImage(file, newTitle == null || newTitle.isBlank() ? null : newTitle.trim(), tags);
    }

    /** Fügt die Markierung hinzu; eine vorhandene Markierung derselben Person wird ersetzt. */
    public ChronikImage withTag(ImageTag tag) {
        List<ImageTag> result = new ArrayList<>();
        for (ImageTag t : tags) {
            if (!t.personId().equals(tag.personId())) {
                result.add(t);
            }
        }
        result.add(tag);
        return new ChronikImage(file, title, result);
    }

    /** Ersetzt eine Markierung (z. B. andere Person oder neue Position). */
    public ChronikImage withTagReplaced(ImageTag oldTag, ImageTag newTag) {
        return withoutTag(oldTag).withTag(newTag);
    }

    public ChronikImage withoutTag(ImageTag tag) {
        List<ImageTag> result = new ArrayList<>(tags);
        result.remove(tag);
        return new ChronikImage(file, title, result);
    }
}
