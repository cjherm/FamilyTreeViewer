package cjherm.familytreeviewer.model;

/**
 * What the user wrote down about a medium besides its title. Blank values become {@code null}.
 *
 * @param date  when it was taken or recorded, in GEDCOM format (e.g. {@code ABT 1946}), or {@code null}
 * @param place where, as in GEDCOM ("city, country"), or {@code null}
 * @param note  free text, possibly several lines, or {@code null}
 */
public record MediaDetails(String date, String place, String note) {

    public static final MediaDetails NONE = new MediaDetails(null, null, null);

    public MediaDetails {
        date = clean(date);
        place = clean(place);
        note = clean(note);
    }

    public boolean isEmpty() {
        return equals(NONE);
    }

    private static String clean(String value) {
        return value == null || value.isBlank() ? null : value.strip().replace("\r\n", "\n").replace('\r', '\n');
    }
}
