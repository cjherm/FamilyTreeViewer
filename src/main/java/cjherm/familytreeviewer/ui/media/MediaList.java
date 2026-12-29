package cjherm.familytreeviewer.ui.media;

import cjherm.familytreeviewer.model.EditDescription;
import cjherm.familytreeviewer.model.FamilyTree;
import cjherm.familytreeviewer.model.MediaItem;

import java.util.ArrayList;
import java.util.List;

/**
 * The media a window pages through ({@link ImageTagWindow}, {@link MediaPlayerWindow}): which one is shown, and
 * the changes of the shown one, each an undo step of its own. Media are kept by file name, so the window always
 * shows the current state of the chronicle (e.g. after undo). No JavaFX here, so it can be tested.
 */
final class MediaList {

    private final FamilyTree tree;
    private final List<String> files;
    private int index;

    /** @param index the medium shown first */
    MediaList(FamilyTree tree, List<MediaItem> media, int index) {
        this.tree = tree;
        this.files = new ArrayList<>(media.stream().map(MediaItem::file).toList());
        this.index = Math.max(0, Math.min(files.size() - 1, index));
    }

    /** The shown medium, or {@code null} if there is none (any more). */
    MediaItem current() {
        return files.isEmpty() ? null : tree.getChronicleData().getMediaItem(files.get(index));
    }

    /** Position of the shown medium, from 0. */
    int index() {
        return index;
    }

    int size() {
        return files.size();
    }

    boolean isEmpty() {
        return files.isEmpty();
    }

    boolean hasPrevious() {
        return index > 0;
    }

    boolean hasNext() {
        return index < files.size() - 1;
    }

    /** Shows another medium; positions outside the list are moved to its ends. */
    void moveTo(int newIndex) {
        index = Math.max(0, Math.min(files.size() - 1, newIndex));
    }

    /** Whether {@code title} (as typed, trimmed) differs from the stored title of the shown medium. */
    boolean titleDiffers(String title) {
        MediaItem item = current();
        if (item == null) {
            return false;
        }
        String old = item.title() == null ? "" : item.title();
        return !title.trim().equals(old);
    }

    /**
     * Replaces the shown medium (title, tags) in one undo step.
     *
     * @return {@code true} if the chronicle changed
     */
    boolean replace(EditDescription.Media description, MediaItem updated) {
        return tree.editMedia(description, d -> d.replaceMediaItem(updated));
    }

    /**
     * Turns the shown image by 90° clockwise, {@code turns} times (negative: counterclockwise), in one undo step.
     *
     * @param width  width of the image as shown before
     * @param height height of the image as shown before
     * @return {@code true} if the chronicle changed
     */
    boolean turnCurrent(int turns, double width, double height) {
        MediaItem item = current();
        return tree.editMedia(EditDescription.Media.of(EditDescription.MediaChange.TURN, item.type()),
                d -> d.turnImage(item.file(), turns, width, height));
    }

    /**
     * Removes the shown medium from the chronicle in one undo step and from the list; afterwards the next one is
     * shown (or the previous one, if it was the last).
     *
     * @return {@code true} if the chronicle changed
     */
    boolean removeCurrent() {
        String file = files.get(index);
        MediaItem item = current();
        EditDescription.Media description = EditDescription.Media.of(EditDescription.MediaChange.REMOVE,
                item == null ? null : item.type());
        boolean changed = tree.editMedia(description, d -> d.removeMediaItem(file));
        files.remove(index);
        moveTo(index);
        return changed;
    }
}
