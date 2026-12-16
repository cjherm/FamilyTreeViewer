package cjherm.familytreeviewer.model;

import java.util.ArrayList;
import java.util.Collection;
import java.util.Collections;
import java.util.LinkedHashMap;
import java.util.List;
import java.util.Map;
import java.util.Objects;

/**
 * Additional data of a chronik that GEDCOM cannot represent
 * (stored in {@code chronik.xml}): images with their person tags and
 * portraits (at most one per person, always a crop of one of the images).
 * Persons are linked by their GEDCOM identifier (e.g. {@code @I3@}).
 */
public final class ChronikData {

    /**
     * Version of the XML format; older versions (1–3, family tree still as a separate GEDCOM
     * file in the archive) are still read. Version 4 contains the family tree in {@code chronik.xml}.
     */
    public static final int FORMAT_VERSION = 4;

    private final List<ChronikImage> images = new ArrayList<>();
    private final Map<String, Portrait> portraits = new LinkedHashMap<>();

    /** {@code true} if there is no additional data. */
    public boolean isEmpty() {
        return images.isEmpty() && portraits.isEmpty();
    }

    // --- Images ----------------------------------------------------------------

    /** All images in the order they were added. */
    public List<ChronikImage> getImages() {
        return Collections.unmodifiableList(images);
    }

    /** Image with this path, or {@code null}. */
    public ChronikImage getImage(String file) {
        return images.stream().filter(i -> i.file().equals(file)).findFirst().orElse(null);
    }

    /** All images on which the person is tagged or with which they are linked. */
    public List<ChronikImage> getImagesOf(String personId) {
        return images.stream().filter(i -> i.shows(personId)).toList();
    }

    public void addImage(ChronikImage image) {
        if (getImage(image.file()) != null) {
            throw new IllegalArgumentException("Bild existiert bereits: " + image.file());
        }
        images.add(image);
    }

    /** Replaces the image with the same path. */
    public void replaceImage(ChronikImage image) {
        for (int i = 0; i < images.size(); i++) {
            if (images.get(i).file().equals(image.file())) {
                images.set(i, image);
                return;
            }
        }
        throw new IllegalArgumentException("Bild nicht gefunden: " + image.file());
    }

    /** Removes the image and all portraits that show a crop of it. */
    public void removeImage(String file) {
        images.removeIf(i -> i.file().equals(file));
        portraits.values().removeIf(p -> p.file().equals(file));
    }

    // --- Portraits ----------------------------------------------------------------

    /** Portrait of the person, or {@code null}. */
    public Portrait getPortrait(String personId) {
        return portraits.get(personId);
    }

    public Collection<Portrait> getPortraits() {
        return Collections.unmodifiableCollection(portraits.values());
    }

    /**
     * Sets or replaces the portrait of the person. The image must belong to the chronik; if the
     * person is not linked to it yet, they are linked (without a spot).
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

    // --- Whole state -----------------------------------------------------------

    public void clear() {
        images.clear();
        portraits.clear();
    }

    /** Copy of the current state (for undo). */
    ChronikData copy() {
        ChronikData copy = new ChronikData();
        copy.restoreFrom(this);
        return copy;
    }

    /** Sets the content to the state of {@code other}. */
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
