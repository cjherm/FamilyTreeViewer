package cjherm.familytreeviewer.model;

import cjherm.familytreeviewer.gedcom.GedcomNode;

/**
 * An event (birth, death, marriage, ...) with date and place in raw GEDCOM format.
 *
 * @param latitude  latitude of the place from {@code PLAC → MAP → LATI}, or {@code null}
 * @param longitude longitude of the place from {@code PLAC → MAP → LONG}, or {@code null}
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

    /** {@code true} if the place has exact coordinates. */
    public boolean hasCoordinates() {
        return latitude != null && longitude != null;
    }

    public boolean isEmpty() {
        return date == null && place == null;
    }

    /**
     * GEDCOM coordinate such as {@code N48.7758} or {@code W0.1278}; also with a sign instead
     * of a compass direction. {@code null} if invalid or outside ±{@code max}.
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
