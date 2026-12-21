package cjherm.familytreeviewer.ui.common;

import cjherm.familytreeviewer.log.Log;
import javafx.collections.ListChangeListener;
import javafx.scene.Node;
import javafx.scene.Parent;
import javafx.scene.Scene;
import javafx.scene.control.ButtonBar;
import javafx.scene.layout.Region;
import javafx.scene.text.Font;
import javafx.stage.Window;
import javafx.stage.WindowEvent;

import java.io.IOException;
import java.io.InputStream;
import java.util.List;
import java.util.Objects;

/**
 * Look of the UI. Every scene of the application (also dialogs, popups and context menus) gets
 * {@code colors.css} with the colour variables plus {@code app.css} with the rules; Modena stays the base
 * stylesheet. Also loads the bundled fonts of the main window (SIL Open Font License, see {@code theme/fonts}).
 * <p>
 * JavaFX shows each weight of a loaded font as its own family, so the CSS chooses the weight by the family
 * name: "Cormorant Garamond Medium" (also italic), "Cormorant Garamond SemiBold", "Cormorant Garamond" (bold),
 * "Alegreya Sans" (regular, italic, bold) and "Alegreya Sans Medium".
 */
public final class Theme {

    private static final String[] FONT_FILES = {
            "CormorantGaramond-Medium.ttf", "CormorantGaramond-MediumItalic.ttf", "CormorantGaramond-SemiBold.ttf",
            "CormorantGaramond-Bold.ttf", "AlegreyaSans-Regular.ttf", "AlegreyaSans-Italic.ttf",
            "AlegreyaSans-Medium.ttf", "AlegreyaSans-Bold.ttf"};

    private static final String COLORS_CSS = resource("colors.css");
    private static final String APP_CSS = resource("app.css");
    /** Style class of the main window's root: the open book. */
    public static final String BOOK_WINDOW = "book-window";
    /** Style class given to the root of every other window (dialogs, popups): sheets of the book's paper. */
    public static final String PAPER_WINDOW = "paper-window";
    private static boolean applied;

    private Theme() {
    }

    /** Loads the fonts and styles all open and future windows; only the first call does something. */
    public static void apply() {
        if (applied) {
            return;
        }
        applied = true;
        loadFonts();
        Window.getWindows().addListener((ListChangeListener<Window>) change -> {
            while (change.next()) {
                for (Window window : change.getAddedSubList()) {
                    watch(window);
                }
            }
        });
        for (Window window : List.copyOf(Window.getWindows())) {
            watch(window);
        }
    }

    /** Registers the bundled fonts with JavaFX; a missing font only falls back to a system font. */
    private static void loadFonts() {
        for (String file : FONT_FILES) {
            try (InputStream in = Theme.class.getResourceAsStream("/cjherm/familytreeviewer/ui/theme/fonts/" + file)) {
                if (in == null || Font.loadFont(in, 12) == null) {
                    Log.warn("ui", "Font not loaded: " + file);
                }
            } catch (IOException e) {
                Log.warn("ui", "Font not loaded: " + file, e);
            }
        }
    }

    private static void watch(Window window) {
        style(window.getScene());
        window.sceneProperty().addListener((obs, old, scene) -> style(scene));
        window.addEventHandler(WindowEvent.WINDOW_SHOWN, e -> remeasureButtonBars(window.getScene()));
    }

    /**
     * A dialog's button bar gives all its buttons the width of the widest one, measured once and kept as their
     * preferred width. Opened from the main window, it measures before the paper look (font, padding) is applied,
     * so texts like "Übernehmen" were cut off. Measured again here, when the window shows with its final look.
     */
    private static void remeasureButtonBars(Scene scene) {
        if (scene == null) {
            return;
        }
        for (Node node : scene.getRoot().lookupAll(".button-bar")) {
            if (node instanceof ButtonBar bar) {
                bar.getButtons().forEach(button -> {
                    if (button instanceof Region region) {
                        region.setPrefWidth(Region.USE_COMPUTED_SIZE);
                    }
                });
                bar.requestLayout();
            }
        }
    }

    private static void markPaper(Parent root) {
        if (root != null && !root.getStyleClass().contains(BOOK_WINDOW)
                && !root.getStyleClass().contains(PAPER_WINDOW)) {
            root.getStyleClass().add(PAPER_WINDOW);
        }
    }

    private static void style(Scene scene) {
        if (scene == null) {
            return;
        }
        List<String> sheets = scene.getStylesheets();
        if (!sheets.contains(COLORS_CSS)) {
            sheets.add(COLORS_CSS);
        }
        if (!sheets.contains(APP_CSS)) {
            sheets.add(APP_CSS);
        }
        markPaper(scene.getRoot());
        scene.rootProperty().addListener((obs, old, root) -> markPaper(root));
    }

    private static String resource(String file) {
        return Objects.requireNonNull(Theme.class.getResource("/cjherm/familytreeviewer/ui/theme/" + file), file).toExternalForm();
    }
}
