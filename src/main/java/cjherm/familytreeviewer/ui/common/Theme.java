package cjherm.familytreeviewer.ui.common;

import cjherm.familytreeviewer.texts.Texts;

import javafx.collections.ListChangeListener;
import javafx.scene.Scene;
import javafx.stage.Window;

import java.util.List;
import java.util.Objects;

/**
 * Colour scheme of the UI. Every scene of the application (also dialogs, popups and context
 * menus) gets {@code app.css} with the rules plus the scheme's file, which only defines the
 * colour variables. Modena stays the base stylesheet.
 */
public enum Theme {

    LIGHT("theme.light", "light.css"),
    DARK("theme.dark", "dark.css");

    private static final String APP_CSS = resource("app.css");
    /** The theme of all windows of the program; switched live from the settings. */
    private static Theme current;

    private final String label;
    private final String stylesheet;

    Theme(String label, String file) {
        this.label = label;
        this.stylesheet = resource(file);
    }

    /** The scheme with this name (as stored in the settings); light if {@code name} is unknown or {@code null}. */
    public static Theme named(String name) {
        for (Theme theme : values()) {
            if (theme.name().equals(name)) {
                return theme;
            }
        }
        return LIGHT;
    }

    /**
     * Applies the scheme to all open and future windows. On the first call the window list is
     * observed for this; afterwards calling it again is enough to switch.
     */
    public static void apply(Theme theme) {
        boolean firstCall = current == null;
        current = Objects.requireNonNull(theme);
        if (firstCall) {
            Window.getWindows().addListener((ListChangeListener<Window>) change -> {
                while (change.next()) {
                    for (Window window : change.getAddedSubList()) {
                        watch(window);
                    }
                }
            });
        }
        for (Window window : List.copyOf(Window.getWindows())) {
            if (firstCall) {
                watch(window);
            } else {
                style(window.getScene());
            }
        }
    }

    private static void watch(Window window) {
        style(window.getScene());
        window.sceneProperty().addListener((obs, old, scene) -> style(scene));
    }

    private static void style(Scene scene) {
        if (scene == null) {
            return;
        }
        List<String> sheets = scene.getStylesheets();
        for (Theme theme : values()) {
            sheets.remove(theme.stylesheet);
        }
        if (!sheets.contains(APP_CSS)) {
            sheets.add(APP_CSS);
        }
        sheets.add(current.stylesheet);
    }

    private static String resource(String file) {
        return Objects.requireNonNull(Theme.class.getResource("/cjherm/familytreeviewer/ui/theme/" + file), file).toExternalForm();
    }

    /** Name for choice lists. */
    @Override
    public String toString() {
        return Texts.get(label);
    }
}
