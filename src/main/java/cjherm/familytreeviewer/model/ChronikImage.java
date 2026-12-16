package cjherm.familytreeviewer.model;

import java.util.ArrayList;
import java.util.List;

/**
 * A media file of the chronik (image, audio or video; the name dates from the time when there
 * were only images) with its person tags. On images, tags can have a spot; for audio and
 * video, persons are only linked ("appears in it"). Immutable; changes create a new instance
 * (important for undo).
 *
 * @param file  path inside the chronik, e.g. {@code media/3f2a….jpg}; unique
 * @param title optional title, or {@code null}
 * @param tags  tags, at most one per person
 */
public record ChronikImage(String file, String title, List<ImageTag> tags) {

    public ChronikImage {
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

    public ChronikImage withTitle(String newTitle) {
        return new ChronikImage(file, newTitle == null || newTitle.isBlank() ? null : newTitle.trim(), tags);
    }

    /** Adds the tag; an existing tag of the same person is replaced. */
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

    /** Replaces a tag (e.g. another person or a new position). */
    public ChronikImage withTagReplaced(ImageTag oldTag, ImageTag newTag) {
        return withoutTag(oldTag).withTag(newTag);
    }

    public ChronikImage withoutTag(ImageTag tag) {
        List<ImageTag> result = new ArrayList<>(tags);
        result.remove(tag);
        return new ChronikImage(file, title, result);
    }
}
