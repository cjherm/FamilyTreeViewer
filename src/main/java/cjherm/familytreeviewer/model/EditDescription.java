package cjherm.familytreeviewer.model;

/**
 * What an undo step changed, shown in the tooltips of undo and redo. The model only records the facts;
 * the UI turns them into a text in the current language.
 */
public sealed interface EditDescription {

    /** What was done to media or portraits. */
    enum MediaChange {
        /** Media files added ({@code count}). */
        ADD,
        /** A medium removed. */
        REMOVE,
        /** The title of a medium changed. */
        TITLE,
        /** The date, place or description of a medium changed. */
        DETAILS,
        /** An image or video turned by 90°. */
        TURN,
        /** A person tagged on a spot of an image. */
        TAG,
        /** A person linked with a medium without a spot. */
        LINK,
        /** A person's tag moved. */
        MOVE_TAG,
        /** A tag changed to another person. */
        CHANGE_TAG,
        /** A tag removed from an image. */
        REMOVE_TAG,
        /** A link removed from audio or video. */
        REMOVE_LINK,
        /** A moment at which a person appears in audio or video added or moved. */
        TIME,
        /** Such a moment removed; the person stays linked. */
        REMOVE_TIME,
        SET_PORTRAIT,
        REMOVE_PORTRAIT,
        /** Missing media files found again ({@code count}). */
        RELINK
    }

    /**
     * Media or portraits were changed.
     *
     * @param change   what was done
     * @param personId the person concerned, or {@code null}
     * @param name     that person's full name at the time (may be empty), or {@code null} if the person is unknown
     * @param type     the type of the medium, or {@code null} (portraits, adding)
     * @param count    number of media added (only for {@link MediaChange#ADD})
     */
    record Media(MediaChange change, String personId, String name, MediaType type, int count)
            implements EditDescription {

        /** A change of a medium of this type that concerns no particular person. */
        public static Media of(MediaChange change, MediaType type) {
            return new Media(change, null, null, type, 0);
        }

        /** {@code count} media files added. */
        public static Media added(int count) {
            return new Media(MediaChange.ADD, null, null, null, count);
        }

        /** The files of {@code count} missing media found again. */
        public static Media relinked(int count) {
            return new Media(MediaChange.RELINK, null, null, null, count);
        }

        /**
         * A change that concerns a person.
         *
         * @param person the person with {@code personId}, or {@code null} if there is none in the tree
         */
        public static Media ofPerson(MediaChange change, String personId, Person person, MediaType type) {
            return new Media(change, personId, person == null ? null : person.getFullName(), type, 0);
        }
    }

    /** A person was edited; {@code name} is the full name after the edit (may be empty). */
    record EditPerson(String name) implements EditDescription {
    }

    /** A person was added; {@code name} is the full name (may be empty). */
    record AddPerson(String name) implements EditDescription {
    }

    /** A person was deleted; {@code name} is the full name (may be empty). */
    record DeletePerson(String name) implements EditDescription {
    }

    /**
     * Another chronicle or GEDCOM file was imported into this one.
     *
     * @param name    the imported file's name without extension
     * @param persons number of persons added
     */
    record ImportChronicle(String name, int persons) implements EditDescription {
    }

    /** All name days were removed. */
    /** The Chronicle Preferences were changed (switching name days off may also remove them). */
    record ChroniclePreferencesChanged() implements EditDescription {
    }

    record RemoveNameDays() implements EditDescription {
    }

    /**
     * Coordinates were added to places.
     *
     * @param place the place if it was only one, otherwise {@code null}
     * @param count number of places
     */
    record PlaceCoordinates(String place, int count) implements EditDescription {
    }
}
