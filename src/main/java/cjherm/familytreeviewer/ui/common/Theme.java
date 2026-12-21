package cjherm.familytreeviewer.ui.common;

import cjherm.familytreeviewer.log.Log;
import cjherm.familytreeviewer.windows.TitleBar;
import javafx.collections.ListChangeListener;
import javafx.scene.Parent;
import javafx.scene.Node;
import javafx.scene.Scene;
import javafx.scene.control.ButtonBar;
import javafx.scene.control.Label;
import javafx.scene.layout.Region;
import javafx.scene.layout.Background;
import javafx.scene.layout.StackPane;
import javafx.scene.paint.Color;
import javafx.scene.paint.Paint;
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
 * stylesheet. Also loads the bundled fonts of the main window (SIL Open Font License, see {@code theme/fonts}) and
 * colours the Windows title bars like the leather ({@link TitleBar}; the colours come from the CSS class
 * {@code window-title-bar}).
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
    /**
     * Colours of the title bars as 0xRRGGBB (bar, title), read from the CSS once; {@code null} until then, empty if
     * the CSS has none (then the title bars stay as they are).
     */
    private static int[] titleBarColours;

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
        window.addEventHandler(WindowEvent.WINDOW_SHOWN, e -> {
            colourTitleBars();
            remeasureButtonBars(window.getScene());
        });
        if (window.isShowing()) {
            colourTitleBars();
        }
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

    private static void colourTitleBars() {
        if (titleBarColours == null) {
            titleBarColours = readTitleBarColours();
        }
        if (titleBarColours.length == 2) {
            TitleBar.colourThreadWindows(titleBarColours[0], titleBarColours[1]);
        }
    }

    /** Background and text colour of the CSS class {@code window-title-bar}. */
    private static int[] readTitleBarColours() {
        Label probe = Styles.style(new Label(), "window-title-bar");
        Scene scene = new Scene(new StackPane(probe));
        scene.getStylesheets().addAll(COLORS_CSS, APP_CSS);
        probe.applyCss();
        Background background = probe.getBackground();
        Paint bar = background == null || background.getFills().isEmpty() ? null : background.getFills().get(0).getFill();
        if (!(bar instanceof Color barColour) || !(probe.getTextFill() instanceof Color textColour)) {
            Log.warn("ui", "No colours for the title bars in the CSS");
            return new int[0];
        }
        return new int[]{rgb(barColour), rgb(textColour)};
    }

    private static int rgb(Color color) {
        return ((int) Math.round(color.getRed() * 255) << 16) | ((int) Math.round(color.getGreen() * 255) << 8)
                | (int) Math.round(color.getBlue() * 255);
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
