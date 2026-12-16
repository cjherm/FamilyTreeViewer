package cjherm.familytreeviewer.model;

import java.util.ArrayList;
import java.util.List;

/**
 * A media file of the chronicle (image, audio or video) with its person tags. On images, tags can have a spot; for audio and
 * video, persons are only linked ("appears in it"). Immutable; changes create a new instance
 * (important for undo).
 *
 * @param file  path inside the chronicle, e.g. {@code media/3f2a….jpg}; unique
 * @param title optional title, or {@code null}
 * @param tags  tags, at most one per person
 */
public record MediaItem(String file, String title, List<MediaTag> tags) {

    public MediaItem {
        tags = List.copyOf(tags);
    }

    /** Type of the file (determined from the extension); {@code IMAGE} also for unknown extensions. */
    public MediaType type() {
        MediaType type = MediaType.of(file);
        return type == null ? MediaType.IMAGE : type;
    }

    public boolean isImage() {
        return type() == MediaType.IMAGE;
    }

    /** {@code true} if the person is tagged on or linked to this medium. */
    public boolean shows(String personId) {
        return tags.stream().anyMatch(t -> t.personId().equals(personId));
    }

    public MediaItem withTitle(String newTitle) {
        return new MediaItem(file, newTitle == null || newTitle.isBlank() ? null : newTitle.trim(), tags);
    }

    /** Adds the tag; an existing tag of the same person is replaced. */
    public MediaItem withTag(MediaTag tag) {
        List<MediaTag> result = new ArrayList<>();
        for (MediaTag t : tags) {
            if (!t.personId().equals(tag.personId())) {
                result.add(t);
            }
        }
        result.add(tag);
        return new MediaItem(file, title, result);
    }

    /** Replaces a tag (e.g. another person or a new position). */
    public MediaItem withTagReplaced(MediaTag oldTag, MediaTag newTag) {
        return withoutTag(oldTag).withTag(newTag);
    }

    public MediaItem withoutTag(MediaTag tag) {
        List<MediaTag> result = new ArrayList<>(tags);
        result.remove(tag);
        return new MediaItem(file, title, result);
    }
}
