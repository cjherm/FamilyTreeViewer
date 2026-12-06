package de.familytreeviewer.model;

import de.familytreeviewer.gedcom.GedcomNode;

/**
 * Ein Ereignis (Geburt, Tod, Heirat, ...) mit Datum und Ort im GEDCOM-Rohformat.
 */
public record Event(String date, String place) {

    static Event from(GedcomNode node) {
        if (node == null) {
            return null;
        }
        return new Event(node.childValue("DATE"), node.childValue("PLAC"));
    }

    public boolean isEmpty() {
        return date == null && place == null;
    }
}
