package cjherm.familytreeviewer.model;

/** Latitude and longitude of a place (WGS 84, as in GEDCOM {@code MAP → LATI/LONG}). */
public record Coordinates(double latitude, double longitude) {
}
