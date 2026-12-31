package cjherm.familytreeviewer.model;

import java.util.ArrayList;
import java.util.List;

/**
 * A media file of the chronicle (image, audio or video) with its person tags. On images, tags can have a spot; for audio and
 * video, persons are only linked ("appears in it"). Immutable; changes create a new instance
 * (important for undo).
 *
 * @param file        where the file is, and the medium's key (unique): relative to the chronicle's folder with "/"
 *                    (e.g. {@code Media/Photos/IMG_0001.jpg}), or an absolute path for a file that was left where it
 *                    was (Chronicle Preferences)
 * @param title       optional title, or {@code null}
 * @param tags        tags, at most one per person
 * @param size        file size in bytes, or {@code null} if not known (to find a missing file again)
 * @param fingerprint checksum of the file's start and end ({@code MediaFiles}), or {@code null} if not known
 * @param quarterTurns how often the image is shown turned by 90° clockwise (0..3); the file itself is never changed.
 *                    Spots of tags and portraits are relative to the image as it is shown, so turned
 * @param details     date, place and description, never {@code null}
 */
public record MediaItem(String file, String title, List<MediaTag> tags, Long size, String fingerprint,
                        int quarterTurns, MediaDetails details) {

    public MediaItem {
        tags = List.copyOf(tags);
        quarterTurns = Math.floorMod(quarterTurns, 4);
    }

    /** A medium without date, place and description. */
    public MediaItem(String file, String title, List<MediaTag> tags, Long size, String fingerprint,
                     int quarterTurns) {
        this(file, title, tags, size, fingerprint, quarterTurns, MediaDetails.NONE);
    }

    /** A medium shown as it is in the file. */
    public MediaItem(String file, String title, List<MediaTag> tags, Long size, String fingerprint) {
        this(file, title, tags, size, fingerprint, 0);
    }

    /** A medium whose size and fingerprint are not known. */
    public MediaItem(String file, String title, List<MediaTag> tags) {
        this(file, title, tags, null, null);
    }

    /** The same medium at another place (e.g. its folder in the chronicle) with the file's size and fingerprint. */
    public MediaItem withFile(String newFile, Long newSize, String newFingerprint) {
        return new MediaItem(newFile, title, tags, newSize, newFingerprint, quarterTurns, details);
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
        return new MediaItem(file, newTitle == null || newTitle.isBlank() ? null : newTitle.trim(), tags, size,
                fingerprint, quarterTurns, details);
    }

    public MediaItem withDetails(MediaDetails newDetails) {
        return new MediaItem(file, title, tags, size, fingerprint, quarterTurns, newDetails);
    }

    /** The image turned further by 90° clockwise, {@code turns} times (negative: counterclockwise), with its tags. */
    public MediaItem turned(int turns) {
        return new MediaItem(file, title, tags.stream().map(t -> t.turned(turns)).toList(), size, fingerprint,
                quarterTurns + turns, details);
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
        return new MediaItem(file, title, result, size, fingerprint, quarterTurns, details);
    }

    /** Adds a moment at which the person appears; links the person if they are not linked yet. */
    public MediaItem withMoment(String personId, MediaMoment moment) {
        if (!shows(personId)) {
            return withTag(MediaTag.withoutPosition(personId).withMoment(moment));
        }
        return withTags(tags.stream().map(t -> t.personId().equals(personId) ? t.withMoment(moment) : t).toList());
    }

    /** Removes a moment; the person stays linked. */
    public MediaItem withoutTime(String personId, long time) {
        return withTags(tags.stream().map(t -> t.personId().equals(personId) ? t.withoutTime(time) : t).toList());
    }

    private MediaItem withTags(List<MediaTag> newTags) {
        return new MediaItem(file, title, newTags, size, fingerprint, quarterTurns, details);
    }

    /** Replaces a tag (e.g. another person or a new position). */
    public MediaItem withTagReplaced(MediaTag oldTag, MediaTag newTag) {
        return withoutTag(oldTag).withTag(newTag);
    }

    public MediaItem withoutTag(MediaTag tag) {
        List<MediaTag> result = new ArrayList<>(tags);
        result.remove(tag);
        return new MediaItem(file, title, result, size, fingerprint, quarterTurns, details);
    }
}
