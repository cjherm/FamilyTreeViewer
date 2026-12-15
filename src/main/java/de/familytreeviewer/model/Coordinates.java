package de.familytreeviewer.model;

/** Breiten- und Längengrad eines Orts (WGS 84, wie in GEDCOM {@code MAP → LATI/LONG}). */
public record Coordinates(double latitude, double longitude) {
}
