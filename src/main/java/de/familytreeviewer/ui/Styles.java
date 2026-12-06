package de.familytreeviewer.ui;

import javafx.scene.control.Label;

/** Gemeinsame Darstellung (Farben, Schrift) der Oberfläche. */
final class Styles {

    /** Rot und fett: Eintrag ist Teil eines Konflikts bzw. braucht Aufmerksamkeit. */
    static final String CONFLICT = "-fx-text-fill: #c62828; -fx-font-weight: bold;";
    /** Rot: Eintrag in einer Liste ist Teil eines Konflikts. */
    static final String CONFLICT_TEXT = "-fx-text-fill: #c62828;";
    /** Rot, klein: Hinweis auf etwas Fehlendes. */
    static final String WARNING_SMALL = "-fx-text-fill: #c62828; -fx-font-size: 11px;";
    /** Grau: Beschriftungen und Nebeninformationen. */
    static final String SECONDARY = "-fx-text-fill: #666;";
    /** Grau, klein: Nebeninformationen in Listen. */
    static final String SECONDARY_SMALL = "-fx-text-fill: #666; -fx-font-size: 11px;";
    /** Hellgrau, klein: Eingabehilfen. */
    static final String HINT = "-fx-text-fill: #888; -fx-font-size: 11px;";
    /** Hellgrau, kursiv: „nicht erfasst“, „keine …“. */
    static final String PLACEHOLDER = "-fx-text-fill: #999; -fx-font-style: italic;";
    static final String BOLD = "-fx-font-weight: bold;";

    private Styles() {
    }

    static Label label(String text, String style) {
        Label label = new Label(text);
        label.setStyle(style);
        return label;
    }

    static Label bold(String text) {
        return label(text, BOLD);
    }

    static Label placeholder(String text) {
        return label(text, PLACEHOLDER);
    }

    /** Kleiner, umbrechender Hinweistext. */
    static Label hint(String text) {
        Label label = label(text, HINT);
        label.setWrapText(true);
        return label;
    }

    /** z. B. „1 Bild“, „3 Bilder“. */
    static String count(int n, String singular, String plural) {
        return n + " " + (n == 1 ? singular : plural);
    }
}
