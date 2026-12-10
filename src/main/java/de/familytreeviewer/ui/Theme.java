package de.familytreeviewer.ui;

import javafx.collections.ListChangeListener;
import javafx.scene.Scene;
import javafx.stage.Window;

import java.util.List;
import java.util.Objects;

/**
 * Farbschema der Oberfläche. Jede Scene der Anwendung (auch Dialoge, Popups und
 * Kontextmenüs) bekommt {@code app.css} mit den Regeln und dazu die Datei des Schemas,
 * die nur die Farbvariablen festlegt. Modena bleibt das Grund-Stylesheet.
 */
public enum Theme {

    LIGHT("Hell", "light.css"),
    DARK("Dunkel", "dark.css");

    private static final String APP_CSS = resource("app.css");
    private static Theme current;

    private final String label;
    private final String stylesheet;

    Theme(String label, String file) {
        this.label = label;
        this.stylesheet = resource(file);
    }

    /**
     * Wendet das Schema auf alle offenen und künftigen Fenster an. Beim ersten Aufruf
     * wird dafür die Fensterliste beobachtet; danach genügt ein erneuter Aufruf zum Umschalten.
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
        return Objects.requireNonNull(Theme.class.getResource("theme/" + file), file).toExternalForm();
    }

    /** Name für Auswahllisten. */
    @Override
    public String toString() {
        return label;
    }
}
