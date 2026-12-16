package cjherm.familytreeviewer.model;

import cjherm.familytreeviewer.gedcom.GedcomNode;

/**
 * A note of a person.
 *
 * @param reference the {@code NOTE} line under the person
 * @param text      the line that holds the text: for inline notes the same as
 *                  {@code reference}, for references ({@code @N1@}) the NOTE record
 */
record Note(GedcomNode reference, GedcomNode text) {
}
