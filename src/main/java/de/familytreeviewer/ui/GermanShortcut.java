package de.familytreeviewer.ui;

import javafx.scene.input.KeyCode;
import javafx.scene.input.KeyCombination;
import javafx.scene.input.KeyEvent;

/**
 * Tastenkürzel Strg + Taste. JavaFX zeigt Kürzel in Menüs immer als „Ctrl+…“ an;
 * diese Variante zeigt stattdessen die deutsche Beschriftung „Strg+…“.
 */
final class GermanShortcut extends KeyCombination {

    private final KeyCode code;

    private GermanShortcut(KeyCode code) {
        super(SHORTCUT_DOWN);
        this.code = code;
    }

    static GermanShortcut of(KeyCode code) {
        return new GermanShortcut(code);
    }

    @Override
    public boolean match(KeyEvent event) {
        return event.getCode() == code && super.match(event);
    }

    @Override
    public String getDisplayText() {
        return "Strg+" + code.getName();
    }

    // Kürzel werden in einer Map der Szene abgelegt: die Taste muss in equals/hashCode eingehen.
    @Override
    public boolean equals(Object obj) {
        return obj instanceof GermanShortcut other && other.code == code && super.equals(obj);
    }

    @Override
    public int hashCode() {
        return 31 * super.hashCode() + code.hashCode();
    }
}
