package de.familytreeviewer.model;

import de.familytreeviewer.gedcom.GedcomNode;

/**
 * Ein Abschnitt im Leben mit Zeitraum: ein Bildungsabschnitt (Kita, Gymnasium, Studium, …;
 * GEDCOM {@code EDUC}) oder ein Beruf ({@code OCCU}). GEDCOM 5.5.1:
 * {@code 1 EDUC Gymnasium} bzw. {@code 1 OCCU Schreiner} mit {@code 2 AGNC} (Einrichtung bzw.
 * Arbeitgeber), {@code 2 DATE} (z. B. {@code FROM 1990 TO 1998}) und {@code 2 PLAC}.
 *
 * @param name   Art bzw. Berufsbezeichnung (z. B. „Gymnasium“, „Schreiner“), oder {@code null}
 * @param agency Einrichtung bzw. Arbeitgeber, oder {@code null}
 * @param date   Zeitraum im GEDCOM-Format, oder {@code null}
 * @param place  Ort, oder {@code null}
 */
public record Activity(String name, String agency, String date, String place) {

    static final String EDUCATION_TAG = "EDUC";
    static final String OCCUPATION_TAG = "OCCU";

    static Activity from(GedcomNode node) {
        return new Activity(blankToNull(node.getValue()), node.childValue("AGNC"),
                node.childValue("DATE"), node.childValue("PLAC"));
    }

    /** {@code true}, wenn nichts eingetragen ist. */
    public boolean isEmpty() {
        return name == null && agency == null && date == null && place == null;
    }

    private static String blankToNull(String value) {
        return value == null || value.isBlank() ? null : value.trim();
    }
}
