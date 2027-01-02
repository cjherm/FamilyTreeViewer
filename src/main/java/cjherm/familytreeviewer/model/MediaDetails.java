package cjherm.familytreeviewer.model;

import java.util.Objects;

/**
 * What the user wrote down about a medium besides its title. Blank values become {@code null}.
 *
 * @param date  when it was taken or recorded, in GEDCOM format (e.g. {@code ABT 1946}), or {@code null}
 * @param place where, as in GEDCOM ("city, country"), or {@code null}
 * @param note  free text, possibly several lines, or {@code null}
 * @param point where the place is on the map, or {@code null} while that is not known; only with a place
 */
public record MediaDetails(String date, String place, String note, Coordinates point) {

    public static final MediaDetails NONE = new MediaDetails(null, null, null, null);

    public MediaDetails {
        date = clean(date);
        place = clean(place);
        note = clean(note);
        point = place == null ? null : point;
    }

    /** Details whose place is not known on the map yet. */
    public MediaDetails(String date, String place, String note) {
        this(date, place, note, null);
    }

    /** New values; the same place stays where it is on the map. */
    public MediaDetails changedTo(String newDate, String newPlace, String newNote) {
        MediaDetails changed = new MediaDetails(newDate, newPlace, newNote);
        return Objects.equals(changed.place, place) ? changed.withPoint(point) : changed;
    }

    /** Whether the other details have a date, place or description that is missing here. */
    boolean lacks(MediaDetails other) {
        return date == null && other.date != null || place == null && other.place != null
                || note == null && other.note != null;
    }

    /** These details; what is missing is taken from the other ones. */
    MediaDetails completedBy(MediaDetails other) {
        return new MediaDetails(date == null ? other.date : date, place == null ? other.place : place,
                note == null ? other.note : note,
                point == null && (place == null || place.equals(other.place)) ? other.point : point);
    }

    public MediaDetails withPoint(Coordinates newPoint) {
        return new MediaDetails(date, place, note, newPoint);
    }

    public boolean isEmpty() {
        return equals(NONE);
    }

    private static String clean(String value) {
        return value == null || value.isBlank() ? null : value.strip().replace("\r\n", "\n").replace('\r', '\n');
    }
}
