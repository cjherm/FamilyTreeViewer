package cjherm.familytreeviewer.ui;

import cjherm.familytreeviewer.texts.Texts;

import javafx.scene.input.KeyCode;
import javafx.scene.input.KeyCombination;
import javafx.scene.input.KeyEvent;

/**
 * Keyboard shortcut Ctrl (+ Shift) + key. JavaFX always shows shortcuts in menus in English
 * ("Ctrl+Shift+…"); this variant shows "Strg+Umschalt+…".
 */
final class GermanShortcut extends KeyCombination {

    private final KeyCode code;
    private final boolean shift;

    private GermanShortcut(KeyCode code, boolean shift) {
        super(shift ? new Modifier[]{SHORTCUT_DOWN, SHIFT_DOWN} : new Modifier[]{SHORTCUT_DOWN});
        this.code = code;
        this.shift = shift;
    }

    /** Ctrl + key. */
    static GermanShortcut of(KeyCode code) {
        return new GermanShortcut(code, false);
    }

    /** Ctrl + Shift + key. */
    static GermanShortcut withShift(KeyCode code) {
        return new GermanShortcut(code, true);
    }

    @Override
    public boolean match(KeyEvent event) {
        return event.getCode() == code && super.match(event);
    }

    @Override
    public String getDisplayText() {
        return Texts.get(shift ? "shortcut.ctrlShift" : "shortcut.ctrl", code.getName());
    }

    // Shortcuts are stored in a map of the scene: the key must be part of equals/hashCode.
    @Override
    public boolean equals(Object obj) {
        return obj instanceof GermanShortcut other && other.code == code && super.equals(obj);
    }

    @Override
    public int hashCode() {
        return 31 * super.hashCode() + code.hashCode();
    }
}
