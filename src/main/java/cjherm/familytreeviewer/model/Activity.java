package cjherm.familytreeviewer.model;

import cjherm.familytreeviewer.gedcom.GedcomNode;

/**
 * A period of a life: an education stage (nursery, grammar school, university, …;
 * GEDCOM {@code EDUC}) or an occupation ({@code OCCU}). GEDCOM 5.5.1:
 * {@code 1 EDUC Gymnasium} or {@code 1 OCCU Schreiner} with {@code 2 AGNC} (institution or
 * employer), {@code 2 DATE} (e.g. {@code FROM 1990 TO 1998}) and {@code 2 PLAC}.
 *
 * @param name   type or job title (e.g. "Gymnasium", "Schreiner"), or {@code null}
 * @param agency institution or employer, or {@code null}
 * @param date   period in GEDCOM format, or {@code null}
 * @param place  place, or {@code null}
 */
public record Activity(String name, String agency, String date, String place) {

    static final String EDUCATION_TAG = "EDUC";
    static final String OCCUPATION_TAG = "OCCU";

    static Activity from(GedcomNode node) {
        return new Activity(blankToNull(node.getValue()), node.childValue("AGNC"),
                node.childValue("DATE"), node.childValue("PLAC"));
    }

    /** {@code true} if nothing is filled in. */
    public boolean isEmpty() {
        return name == null && agency == null && date == null && place == null;
    }

    private static String blankToNull(String value) {
        return value == null || value.isBlank() ? null : value.trim();
    }
}
