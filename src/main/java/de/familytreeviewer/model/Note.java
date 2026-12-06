package de.familytreeviewer.model;

import de.familytreeviewer.gedcom.GedcomNode;

/**
 * Eine Notiz einer Person.
 *
 * @param reference die {@code NOTE}-Zeile unter der Person
 * @param text      die Zeile, die den Text enthält: bei Inline-Notizen dieselbe wie
 *                  {@code reference}, bei Verweisen ({@code @N1@}) der NOTE-Datensatz
 */
record Note(GedcomNode reference, GedcomNode text) {
}
