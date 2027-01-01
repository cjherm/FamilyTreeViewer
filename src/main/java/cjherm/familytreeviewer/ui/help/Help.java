package cjherm.familytreeviewer.ui.help;

import cjherm.familytreeviewer.texts.Texts;
import cjherm.familytreeviewer.ui.common.Styles;
import javafx.scene.Node;
import javafx.scene.Parent;
import javafx.scene.Scene;
import javafx.scene.control.Button;
import javafx.scene.control.Tooltip;
import javafx.scene.input.KeyCode;
import javafx.scene.input.KeyEvent;
import javafx.scene.layout.GridPane;
import javafx.stage.Window;

/**
 * How the other windows take part in the help: {@link #on} says which entry of the manual explains a control, and
 * {@link #button} adds the "?" button with the question mark pointer and F1 to a window.
 * <p>
 * The entries are sections of the reference part ({@code manual/default/reference.md}); {@code ManualTest} checks that
 * each one exists.
 */
public final class Help {

    /** Key in a node's properties: the ID of its entry. */
    private static final String ENTRY = "helpEntry";

    private Help() {
    }

    /** The entry {@code id} explains this node and everything in it without an entry of its own. */
    public static <T extends Node> T on(T node, String id) {
        node.getProperties().put(ENTRY, id);
        return node;
    }

    /** {@link #on} for everything in the rows {@code from} (inclusive) to {@code to} (exclusive) of a form. */
    public static void onRows(GridPane grid, int from, int to, String id) {
        for (Node node : grid.getChildren()) {
            Integer row = GridPane.getRowIndex(node);
            if (row != null && row >= from && row < to) {
                on(node, id);
            }
        }
    }

    /** The entry set on exactly this node, or {@code null}. */
    static String entryOf(Node node) {
        return node.hasProperties() && node.getProperties().get(ENTRY) instanceof String id ? id : null;
    }

    /**
     * The "?" button of a window: a click starts the question mark pointer. The window then also opens its entry with
     * F1, and an open manual stays usable while it is shown.
     *
     * @param windowEntry entry of the window, also for everything in it that has none
     */
    public static Button button(String windowEntry) {
        Button button = Styles.style(new Button("?"), "help-button");
        button.setFocusTraversable(false);
        button.setTooltip(new Tooltip(Texts.get("manual.pointerTooltip")));
        button.setAccessibleText(Texts.get("manual.pointer"));
        button.setOnAction(e -> HelpPointer.start(button.getScene(), windowEntry));
        on(button, "help-pointer");
        button.sceneProperty().addListener((obs, old, scene) -> {
            if (scene != null) {
                addKey(scene, windowEntry);
            }
        });
        return button;
    }

    /** F1 opens the entry; for windows without a "?" button. */
    public static void addKey(Scene scene, String windowEntry) {
        Parent root = scene.getRoot();
        if (root != null && root.getProperties().putIfAbsent("helpKey", windowEntry) != null) {
            return; // the button only moved within the window
        }
        scene.addEventFilter(KeyEvent.KEY_PRESSED, e -> {
            if (e.getCode() == KeyCode.F1) {
                e.consume();
                show(scene.getWindow(), windowEntry);
            }
        });
        if (scene.getWindow() != null) {
            ManualWindow.follow(scene.getWindow());
        }
        scene.windowProperty().addListener((obs, old, window) -> {
            if (window != null) {
                ManualWindow.follow(window);
            }
        });
    }

    /** Opens the manual at its beginning. */
    public static void showManual(Window owner) {
        show(owner, null);
    }

    /** Opens the manual at an entry, or at its beginning for {@code null}. */
    static void show(Window owner, String id) {
        ManualWindow.show(owner, id);
    }
}
