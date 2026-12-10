package de.familytreeviewer.model;

import de.familytreeviewer.gedcom.GedcomNode;

/**
 * Ein Ereignis (Geburt, Tod, Heirat, ...) mit Datum und Ort im GEDCOM-Rohformat.
 *
 * @param latitude  Breitengrad des Orts aus {@code PLAC → MAP → LATI}, oder {@code null}
 * @param longitude Längengrad des Orts aus {@code PLAC → MAP → LONG}, oder {@code null}
 */
public record Event(String date, String place, Double latitude, Double longitude) {

    public Event(String date, String place) {
        this(date, place, null, null);
    }

    static Event from(GedcomNode node) {
        if (node == null) {
            return null;
        }
        Double latitude = null;
        Double longitude = null;
        GedcomNode map = node.child("PLAC").flatMap(p -> p.child("MAP")).orElse(null);
        if (map != null) {
            latitude = coordinate(map.childValue("LATI"), 'N', 'S', 90);
            longitude = coordinate(map.childValue("LONG"), 'E', 'W', 180);
            if (latitude == null || longitude == null) {
                latitude = null;
                longitude = null;
            }
        }
        return new Event(node.childValue("DATE"), node.childValue("PLAC"), latitude, longitude);
    }

    /** {@code true}, wenn der Ort genaue Koordinaten hat. */
    public boolean hasCoordinates() {
        return latitude != null && longitude != null;
    }

    public boolean isEmpty() {
        return date == null && place == null;
    }

    /**
     * GEDCOM-Koordinate wie {@code N48.7758} oder {@code W0.1278}; auch ohne Himmelsrichtung
     * mit Vorzeichen. {@code null}, wenn ungültig oder außerhalb von ±{@code max}.
     */
    static Double coordinate(String text, char positive, char negative, double max) {
        if (text == null || text.isBlank()) {
            return null;
        }
        String s = text.trim().toUpperCase().replace(',', '.');
        double sign = 1;
        if (s.charAt(0) == positive) {
            s = s.substring(1);
        } else if (s.charAt(0) == negative) {
            sign = -1;
            s = s.substring(1);
        }
        try {
            double value = sign * Double.parseDouble(s.trim());
            return Math.abs(value) <= max ? value : null;
        } catch (NumberFormatException e) {
            return null;
        }
    }
}
