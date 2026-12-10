package de.familytreeviewer.model;

import java.util.ArrayList;
import java.util.List;

/**
 * Eine Mediendatei der Chronik (Bild, Audio oder Video; der Name stammt aus der Zeit, als es nur
 * Bilder gab) mit ihren Personen-Markierungen. Auf Bildern können Markierungen eine Stelle haben;
 * bei Audio und Video sind Personen nur verknüpft („kommt vor“). Unveränderlich; Änderungen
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

    /** Art der Datei (über die Endung bestimmt); {@code IMAGE} auch bei unbekannter Endung. */
    public MediaType type() {
        MediaType type = MediaType.of(file);
        return type == null ? MediaType.IMAGE : type;
    }

    public boolean isImage() {
        return type() == MediaType.IMAGE;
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
