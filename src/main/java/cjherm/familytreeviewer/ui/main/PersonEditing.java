package cjherm.familytreeviewer.ui.main;

import cjherm.familytreeviewer.model.ChronicleData;
import cjherm.familytreeviewer.model.Conflict;
import cjherm.familytreeviewer.model.FamilyTree;
import cjherm.familytreeviewer.model.MediaItem;
import cjherm.familytreeviewer.model.Person;
import cjherm.familytreeviewer.model.PersonData;
import cjherm.familytreeviewer.ui.person.PersonEditDialog;

import java.io.File;
import java.util.List;
import java.util.Objects;
import java.util.Optional;
import java.util.Set;
import java.util.function.Consumer;
import java.util.function.Function;

/**
 * The decisions of the edit flow after the person dialog (no dialogs here, so they can be tested): which
 * conflicts change the data, whether the portrait really changed, and the one media edit that goes into
 * the same undo step as the person edit.
 */
final class PersonEditing {

    private PersonEditing() {
    }

    /**
     * Asks for every newly arising conflict how it should be resolved.
     *
     * @param question    asks the user; empty means "Cancel"
     * @param removeLinks receives the conflict types whose contradicting links should be removed
     * @return the possibly adjusted data, or empty on "Cancel"
     */
    static Optional<PersonData> resolveConflicts(FamilyTree tree, Person person, PersonData data,
                                                 Set<Conflict.Type> removeLinks,
                                                 Function<Conflict, Optional<Conflict.Resolution>> question) {
        for (Conflict conflict : tree.findNewConflicts(person, data)) {
            Optional<Conflict.Resolution> resolution = question.apply(conflict);
            if (resolution.isEmpty()) {
                return Optional.empty();
            }
            switch (resolution.get()) {
                case FLAG_IS_RIGHT -> removeLinks.add(conflict.type());
                case ENTRIES_ARE_RIGHT -> data = conflict.type() == Conflict.Type.NO_CHILDREN
                        ? data.withNoChildren(false)
                        : data.withNoSiblings(false);
                case KEEP_BOTH -> {
                }
            }
        }
        return Optional.of(data);
    }

    /** {@code true} if the choice in the dialog actually changes the stored portrait. */
    static boolean portraitChanged(FamilyTree tree, Person person, PersonEditDialog.PortraitChange change) {
        if (change == null) {
            return false;
        }
        return !Objects.equals(change.portrait(), tree.getChronicleData().getPortrait(person.getId()))
                || change.newImage() != null;
    }

    /**
     * The files added in the dialog that still have to be copied: without the one the new portrait was cut from (it
     * is already copied and comes with the portrait).
     */
    static List<File> filesToImport(List<File> added, PersonEditDialog.PortraitChange portrait) {
        File used = usedAddedFile(added, portrait);
        return used == null ? added : added.stream().filter(f -> !f.equals(used)).toList();
    }

    /**
     * The image a portrait was cut from if it is one of the files added in the dialog, so it is opened for tagging
     * like the others; otherwise {@code null}.
     */
    static MediaItem addedPortraitImage(List<File> added, PersonEditDialog.PortraitChange portrait) {
        return usedAddedFile(added, portrait) != null ? portrait.newImage() : null;
    }

    private static File usedAddedFile(List<File> added, PersonEditDialog.PortraitChange portrait) {
        if (portrait == null || portrait.newImage() == null || portrait.source() == null) {
            return null;
        }
        return added.contains(portrait.source()) ? portrait.source() : null;
    }

    /**
     * The media part of the edit: adds the new media files (links those already here), then applies the portrait change.
     *
     * @param portraitEdit the portrait change, or {@code null} if the portrait stays
     * @return {@code null} if nothing changes
     */
    static Consumer<ChronicleData> mediaEdit(List<MediaItem> newMedia, Consumer<ChronicleData> portraitEdit) {
        Consumer<ChronicleData> edit = newMedia.isEmpty() ? null : d -> newMedia.forEach(d::addOrLink);
        if (portraitEdit != null) {
            edit = edit == null ? portraitEdit : edit.andThen(portraitEdit);
        }
        return edit;
    }
}
