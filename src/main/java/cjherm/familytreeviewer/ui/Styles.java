package cjherm.familytreeviewer.ui;

import javafx.scene.Node;
import javafx.scene.control.Label;

/**
 * Shared look of the UI: names of the CSS classes from {@code theme/app.css}.
 * Colours live only in the stylesheets, so the colour scheme ({@link Theme}) applies everywhere.
 */
final class Styles {

    /** Red and bold: the entry is part of a conflict or needs attention. */
    static final String CONFLICT = "conflict-bold";
    /** Red: an entry in a list is part of a conflict. */
    static final String CONFLICT_TEXT = "conflict";
    /** Red, small: hint at something missing. */
    static final String WARNING_SMALL = "warning-small";
    /** Grey: labels and secondary information. */
    static final String SECONDARY = "secondary";
    /** Grey, small: secondary information in lists. */
    static final String SECONDARY_SMALL = "secondary-small";
    /** Light grey, small: input hints. */
    static final String HINT = "hint";
    /** Light grey, italic: "nicht erfasst", "keine …". */
    static final String PLACEHOLDER = "placeholder";
    static final String BOLD = "bold";
    /** Highlighted, warm: upcoming birthday. */
    static final String BIRTHDAY = "birthday";

    private Styles() {
    }

    /** Adds the CSS class to the node (at most once). */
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

    /** Small, wrapping hint text. */
    static Label hint(String text) {
        Label label = label(text, HINT);
        label.setWrapText(true);
        return label;
    }

    /** E.g. "1 Bild", "3 Bilder". */
    static String count(int n, String singular, String plural) {
        return n + " " + (n == 1 ? singular : plural);
    }
}
