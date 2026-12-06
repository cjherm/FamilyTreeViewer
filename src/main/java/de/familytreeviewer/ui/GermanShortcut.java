package de.familytreeviewer.ui;

import javafx.scene.input.KeyCode;
import javafx.scene.input.KeyCombination;
import javafx.scene.input.KeyEvent;

/**
 * Tastenkürzel Strg (+ Umschalt) + Taste. JavaFX zeigt Kürzel in Menüs immer englisch
 * („Ctrl+Shift+…“) an; diese Variante zeigt „Strg+Umschalt+…“.
 */
final class GermanShortcut extends KeyCombination {

    private final KeyCode code;
    private final boolean shift;

    private GermanShortcut(KeyCode code, boolean shift) {
        super(shift ? new Modifier[]{SHORTCUT_DOWN, SHIFT_DOWN} : new Modifier[]{SHORTCUT_DOWN});
        this.code = code;
        this.shift = shift;
    }

    /** Strg + Taste. */
    static GermanShortcut of(KeyCode code) {
        return new GermanShortcut(code, false);
    }

    /** Strg + Umschalt + Taste. */
    static GermanShortcut withShift(KeyCode code) {
        return new GermanShortcut(code, true);
    }

    @Override
    public boolean match(KeyEvent event) {
        return event.getCode() == code && super.match(event);
    }

    @Override
    public String getDisplayText() {
        return "Strg+" + (shift ? "Umschalt+" : "") + code.getName();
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
