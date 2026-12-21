package cjherm.familytreeviewer.ui.common;

import javafx.scene.Node;
import javafx.scene.control.Label;

/**
 * Shared look of the UI: names of the CSS classes from {@code theme/app.css}.
 * Colours live only in the stylesheets, so the colour scheme ({@link Theme}) applies everywhere.
 */
public final class Styles {

    /** Red and bold: the entry is part of a conflict or needs attention. */
    public static final String CONFLICT = "conflict-bold";
    /** Red: an entry in a list is part of a conflict. */
    public static final String CONFLICT_TEXT = "conflict";
    /** Red, small: hint at something missing. */
    public static final String WARNING_SMALL = "warning-small";
    /** Grey: labels and secondary information. */
    public static final String SECONDARY = "secondary";
    /** Grey, small: secondary information in lists. */
    public static final String SECONDARY_SMALL = "secondary-small";
    /** Light grey, small: input hints. */
    static final String HINT = "hint";
    /** Light grey, italic: placeholders and hints. */
    static final String PLACEHOLDER = "placeholder";
    static final String BOLD = "bold";
    /** Highlighted, warm: upcoming birthday. */
    public static final String BIRTHDAY = "birthday";

    private Styles() {
    }

    /** Adds the CSS class to the node (at most once). */
    public static <T extends Node> T style(T node, String styleClass) {
        if (!node.getStyleClass().contains(styleClass)) {
            node.getStyleClass().add(styleClass);
        }
        return node;
    }

    public static Label label(String text, String styleClass) {
        return style(new Label(text), styleClass);
    }

    public static Label bold(String text) {
        return label(text, BOLD);
    }

    public static Label placeholder(String text) {
        return label(text, PLACEHOLDER);
    }

    /**
     * "No persons yet" in larger letters, shown centred on the pages and in the register while a chronicle has no
     * persons (user's wish 2026-12-21); lets clicks through.
     */
    public static Label emptyChronicle(String text) {
        Label label = label(text, "empty-chronicle");
        label.setMouseTransparent(true);
        return label;
    }

    /** Small, wrapping hint text. */
    public static Label hint(String text) {
        Label label = label(text, HINT);
        label.setWrapText(true);
        return label;
    }

}
