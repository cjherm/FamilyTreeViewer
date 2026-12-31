package cjherm.familytreeviewer.model;

import java.util.ArrayList;
import java.util.Collection;
import java.util.Collections;
import java.util.LinkedHashMap;
import java.util.List;
import java.util.Map;
import java.util.Objects;

/**
 * Additional data of a chronicle that GEDCOM cannot represent
 * (stored in {@code chronik.xml}): media files with their person tags and
 * portraits (at most one per person, always a crop of one of the images).
 * Persons are linked by their GEDCOM identifier (e.g. {@code @I3@}).
 */
public final class ChronicleData {

    /**
     * Version of the XML format; older versions (1–3, family tree still as a separate GEDCOM
     * file in the archive) are still read. Version 4 contains the family tree in {@code chronik.xml}. Since version 5
     * the media are no longer in the chronicle file but in the folder {@code Media} next to it, or where they were
     * (Chronicle Preferences); each with its size and fingerprint.
     */
    public static final int FORMAT_VERSION = 5;

    private final List<MediaItem> media = new ArrayList<>();
    private final Map<String, Portrait> portraits = new LinkedHashMap<>();

    /** {@code true} if there is no additional data. */
    public boolean isEmpty() {
        return media.isEmpty() && portraits.isEmpty();
    }

    // --- Media -----------------------------------------------------------------

    /** All media files in the order they were added. */
    public List<MediaItem> getMediaItems() {
        return Collections.unmodifiableList(media);
    }

    /** Media file with this path, or {@code null}. */
    public MediaItem getMediaItem(String file) {
        return media.stream().filter(i -> i.file().equals(file)).findFirst().orElse(null);
    }

    /** All media files on which the person is tagged or with which they are linked. */
    public List<MediaItem> getMediaOf(String personId) {
        return media.stream().filter(i -> i.shows(personId)).toList();
    }

    public void addMediaItem(MediaItem item) {
        if (getMediaItem(item.file()) != null) {
            throw new IllegalArgumentException("Media file already exists: " + item.file());
        }
        media.add(item);
    }

    /**
     * Adds the media file, or, if it is already here, only the tags of persons not yet on it; their tags and the
     * title here stay.
     */
    public void addOrLink(MediaItem item) {
        MediaItem here = getMediaItem(item.file());
        if (here == null) {
            media.add(item);
            return;
        }
        for (MediaTag tag : item.tags()) {
            if (!here.shows(tag.personId())) {
                here = here.withTag(tag);
            }
        }
        replaceMediaItem(here);
    }

    /** Replaces the media file with the same path. */
    public void replaceMediaItem(MediaItem item) {
        for (int i = 0; i < media.size(); i++) {
            if (media.get(i).file().equals(item.file())) {
                media.set(i, item);
                return;
            }
        }
        throw new IllegalArgumentException("Media file not found: " + item.file());
    }

    /**
     * Turns an image or video by 90° clockwise, {@code turns} times (negative: counterclockwise), with its tags and the
     * portraits taken from it.
     *
     * @param width  width of the image as shown before
     * @param height height of the image as shown before
     */
    public void turnImage(String file, int turns, double width, double height) {
        MediaItem item = getMediaItem(file);
        if (item == null || item.type() == MediaType.AUDIO) {
            throw new IllegalArgumentException("Image or video not found: " + file);
        }
        replaceMediaItem(item.turned(turns));
        portraits.replaceAll((person, p) -> p.file().equals(file) ? p.turned(turns, width, height) : p);
    }

    /** Removes the media file and all portraits that show a crop of it. */
    public void removeMediaItem(String file) {
        media.removeIf(i -> i.file().equals(file));
        portraits.values().removeIf(p -> p.file().equals(file));
    }

    /**
     * Gives a medium a new key (file), keeping its place in the order; portraits of it follow. Not an undo step:
     * only for converting a chronicle right after loading.
     */
    public void moveMediaItem(String file, MediaItem moved) {
        for (int i = 0; i < media.size(); i++) {
            if (media.get(i).file().equals(file)) {
                if (!moved.file().equals(file) && getMediaItem(moved.file()) != null) {
                    throw new IllegalArgumentException("Media file already exists: " + moved.file());
                }
                media.set(i, moved);
                portraits.replaceAll((person, p) -> p.file().equals(file)
                        ? new Portrait(p.personId(), moved.file(), p.x(), p.y(), p.size()) : p);
                return;
            }
        }
        throw new IllegalArgumentException("Media file not found: " + file);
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
     * Sets or replaces the portrait of the person. The image must belong to the chronicle; if the
     * person is not linked to it yet, they are linked (without a spot).
     */
    public void setPortrait(Portrait portrait) {
        MediaItem image = getMediaItem(portrait.file());
        if (image == null || !image.isImage()) {
            throw new IllegalArgumentException("Image not found: " + portrait.file());
        }
        if (!image.shows(portrait.personId())) {
            replaceMediaItem(image.withTag(MediaTag.withoutPosition(portrait.personId())));
        }
        portraits.put(portrait.personId(), portrait);
    }

    public void removePortrait(String personId) {
        portraits.remove(personId);
    }

    // --- Whole state -----------------------------------------------------------

    public void clear() {
        media.clear();
        portraits.clear();
    }

    /** Copy of the current state (for undo). */
    public ChronicleData copy() {
        ChronicleData copy = new ChronicleData();
        copy.restoreFrom(this);
        return copy;
    }

    /** Sets the content to the state of {@code other}. */
    public void restoreFrom(ChronicleData other) {
        media.clear();
        media.addAll(other.media);
        portraits.clear();
        portraits.putAll(other.portraits);
    }

    @Override
    public boolean equals(Object o) {
        return o instanceof ChronicleData other && media.equals(other.media) && portraits.equals(other.portraits);
    }

    @Override
    public int hashCode() {
        return Objects.hash(media, portraits);
    }
}
