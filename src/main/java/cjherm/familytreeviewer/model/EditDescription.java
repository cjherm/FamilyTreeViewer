package cjherm.familytreeviewer.model;

/**
 * What an undo step changed, shown in the tooltips of undo and redo. The model only records the facts;
 * the UI turns them into a text in the current language.
 */
public sealed interface EditDescription {

    /** A text the UI has already built (media edits, portraits). */
    record Text(String text) implements EditDescription {
    }

    /** A person was edited; {@code name} is the full name after the edit (may be empty). */
    record EditPerson(String name) implements EditDescription {
    }

    /** All name days were removed. */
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
