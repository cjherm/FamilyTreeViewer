package de.familytreeviewer.ui;

import javafx.scene.Node;
import javafx.scene.control.Label;

/**
 * Gemeinsame Darstellung der Oberfläche: Namen der CSS-Klassen aus {@code theme/app.css}.
 * Farben stehen nur in den Stylesheets, damit das Farbschema ({@link Theme}) überall greift.
 */
final class Styles {

    /** Rot und fett: Eintrag ist Teil eines Konflikts bzw. braucht Aufmerksamkeit. */
    static final String CONFLICT = "conflict-bold";
    /** Rot: Eintrag in einer Liste ist Teil eines Konflikts. */
    static final String CONFLICT_TEXT = "conflict";
    /** Rot, klein: Hinweis auf etwas Fehlendes. */
    static final String WARNING_SMALL = "warning-small";
    /** Grau: Beschriftungen und Nebeninformationen. */
    static final String SECONDARY = "secondary";
    /** Grau, klein: Nebeninformationen in Listen. */
    static final String SECONDARY_SMALL = "secondary-small";
    /** Hellgrau, klein: Eingabehilfen. */
    static final String HINT = "hint";
    /** Hellgrau, kursiv: „nicht erfasst“, „keine …“. */
    static final String PLACEHOLDER = "placeholder";
    static final String BOLD = "bold";
    /** Hervorgehoben, warm: bevorstehender Geburtstag. */
    static final String BIRTHDAY = "birthday";

    private Styles() {
    }

    /** Fügt dem Element die CSS-Klasse hinzu (höchstens einmal). */
    static <T extends Node> T style(T node, String styleClass) {
        if (!node.getStyleClass().contains(styleClass)) {
            node.getStyleClass().add(styleClass);
        }
        return node;
    }

    static Label label(String text, String styleClass) {
        return style(new Label(text), styleClass);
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
