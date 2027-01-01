package cjherm.familytreeviewer.ui.help;

import cjherm.familytreeviewer.log.Log;
import cjherm.familytreeviewer.texts.Texts;
import cjherm.familytreeviewer.ui.common.Styles;
import javafx.beans.InvalidationListener;
import javafx.geometry.Bounds;
import javafx.geometry.Point2D;
import javafx.scene.Cursor;
import javafx.scene.Group;
import javafx.scene.ImageCursor;
import javafx.scene.Node;
import javafx.scene.Parent;
import javafx.scene.Scene;
import javafx.scene.SnapshotParameters;
import javafx.scene.control.Label;
import javafx.scene.control.ScrollPane;
import javafx.scene.image.WritableImage;
import javafx.scene.input.MouseButton;
import javafx.scene.input.ScrollEvent;
import javafx.scene.layout.Pane;
import javafx.scene.layout.Region;
import javafx.scene.paint.Color;
import javafx.scene.shape.SVGPath;
import javafx.scene.text.Text;
import javafx.stage.Popup;
import javafx.stage.Window;

import java.util.List;
import java.util.function.Predicate;

/**
 * The question mark pointer: what lies under it gets a frame, a click opens its entry in the manual. A nearly
 * invisible sheet over the whole window catches the mouse meanwhile, so nothing in the window is triggered, and
 * switched-off controls can be asked about too. Ends after a click, with Esc, the right mouse button, or when the window
 * is moved or left.
 */
final class HelpPointer {

    private static final String ARROW = "M1 1 L1 20 L5.5 15.8 L8.6 23 L11.8 21.6 L8.8 14.6 L15 14.6 Z";
    private static final double CURSOR_SIZE = 32;
    /** Distance of the frame from what it marks. */
    private static final double FRAME = 3;
    /** Distance of the hint from the edge of the window. */
    private static final double HINT_MARGIN = 14;

    private final Scene scene;
    private final String windowEntry;
    private final Popup popup = new Popup();
    private final Pane sheet = Styles.style(new Pane(), "help-sheet");
    private final Region frame = Styles.style(new Region(), "help-frame");
    private final Label hint = Styles.label(Texts.get("manual.pointerHint"), "toast");

    private HelpPointer(Scene scene, String windowEntry) {
        this.scene = scene;
        this.windowEntry = windowEntry;
    }

    /** @param windowEntry opened by a click on something without an entry of its own */
    static void start(Scene scene, String windowEntry) {
        new HelpPointer(scene, windowEntry).show();
    }

    private void show() {
        Window window = scene.getWindow();
        Log.info("ui", "Help pointer started: " + windowEntry);
        sheet.setPrefSize(scene.getWidth(), scene.getHeight());
        frame.setManaged(false);
        frame.setVisible(false);
        frame.setMouseTransparent(true);
        hint.setMouseTransparent(true);
        sheet.getChildren().addAll(frame, hint);
        sheet.setOnMouseMoved(e -> mark(e.getX(), e.getY()));
        sheet.setOnMouseClicked(e -> {
            popup.hide();
            if (e.getButton() == MouseButton.PRIMARY) {
                Node node = entryAt(scene.getRoot(), e.getX(), e.getY());
                Help.show(window, node == null ? windowEntry : Help.entryOf(node));
            }
        });
        sheet.setOnScroll(e -> {
            scroll(e);
            mark(e.getX(), e.getY());
        });

        popup.getContent().add(sheet);
        popup.setAutoFix(false);
        popup.setHideOnEscape(true);
        InvalidationListener end = o -> popup.hide();
        List.of(window.xProperty(), window.yProperty(), window.widthProperty(), window.heightProperty(),
                window.focusedProperty()).forEach(property -> property.addListener(end));
        popup.setOnHidden(e -> List.of(window.xProperty(), window.yProperty(), window.widthProperty(),
                window.heightProperty(), window.focusedProperty()).forEach(property -> property.removeListener(end)));
        popup.show(window, window.getX() + scene.getX(), window.getY() + scene.getY());
        hint.applyCss();
        hint.autosize();
        placeHint(0);
        sheet.setCursor(cursor());
    }

    /** The hint lies at the bottom, or at the top while the pointer is down there, so it hides nothing of interest. */
    private void placeHint(double pointerY) {
        double bottom = scene.getHeight() - hint.getHeight() - HINT_MARGIN;
        hint.relocate(Math.max(0, (scene.getWidth() - hint.getWidth()) / 2),
                pointerY > bottom - hint.getHeight() ? HINT_MARGIN : bottom);
    }

    /** Puts the frame around what a click would explain. */
    private void mark(double x, double y) {
        placeHint(y);
        Node node = entryAt(scene.getRoot(), x, y);
        frame.setVisible(node != null);
        if (node != null) {
            Bounds area = node.localToScene(ownArea(node));
            double left = Math.max(0, area.getMinX() - FRAME);
            double top = Math.max(0, area.getMinY() - FRAME);
            frame.resizeRelocate(left, top, Math.min(scene.getWidth(), area.getMaxX() + FRAME) - left,
                    Math.min(scene.getHeight(), area.getMaxY() + FRAME) - top);
        }
    }

    /** The wheel moves the scroll area under the pointer, so everything in a long form can be reached. */
    private void scroll(ScrollEvent e) {
        Node node = at(scene.getRoot(), e.getX(), e.getY(), n -> n instanceof ScrollPane);
        if (node instanceof ScrollPane pane && pane.getContent() != null) {
            double hidden = pane.getContent().getLayoutBounds().getHeight() - pane.getViewportBounds().getHeight();
            if (hidden > 0) {
                pane.setVvalue(Math.max(0, Math.min(1, pane.getVvalue() - e.getDeltaY() / hidden)));
            }
        }
    }

    // --- What lies under the pointer ---------------------------------------------------

    /** The innermost node with an entry at this place of the scene, or {@code null}. */
    static Node entryAt(Node root, double x, double y) {
        return at(root, x, y, node -> Help.entryOf(node) != null);
    }

    /**
     * Searched here instead of taking the target of the mouse events: those skip switched-off controls.
     */
    private static Node at(Node node, double x, double y, Predicate<Node> wanted) {
        if (!node.isVisible()) {
            return null;
        }
        Point2D point = node.sceneToLocal(x, y);
        if (point == null || !node.getBoundsInLocal().contains(point)) {
            return null;
        }
        Node clip = node.getClip();
        if (clip != null && !clip.contains(clip.parentToLocal(point))) {
            return null; // e.g. scrolled out of sight
        }
        if (node instanceof Parent parent) {
            List<Node> children = parent.getChildrenUnmodifiable();
            for (int i = children.size() - 1; i >= 0; i--) { // the topmost first
                Node found = at(children.get(i), x, y, wanted);
                if (found != null) {
                    return found;
                }
            }
        }
        return wanted.test(node) && ownArea(node).contains(point) ? node : null;
    }

    /** Without the shadow of a control. */
    private static Bounds ownArea(Node node) {
        return node instanceof Region ? node.getLayoutBounds() : node.getBoundsInLocal();
    }

    // --- Cursor ------------------------------------------------------------------------

    /** An arrow with a question mark; its colours come from the style sheet. */
    private Cursor cursor() {
        SVGPath arrow = Styles.style(new SVGPath(), "help-cursor");
        arrow.setContent(ARROW);
        Text sign = Styles.style(new Text(15, 27, "?"), "help-cursor");
        sign.getStyleClass().add("sign");
        // the empty corner keeps the picture square, so the tip of the arrow stays where it is
        Pane picture = new Pane(new Group(arrow), sign);
        picture.setMinSize(CURSOR_SIZE, CURSOR_SIZE);
        picture.setMaxSize(CURSOR_SIZE, CURSOR_SIZE);
        picture.resize(CURSOR_SIZE, CURSOR_SIZE);
        picture.setManaged(false);
        sheet.getChildren().add(picture);
        picture.applyCss();
        picture.layout();
        SnapshotParameters transparent = new SnapshotParameters();
        transparent.setFill(Color.TRANSPARENT);
        WritableImage image = picture.snapshot(transparent, new WritableImage((int) CURSOR_SIZE, (int) CURSOR_SIZE));
        sheet.getChildren().remove(picture);
        return new ImageCursor(image, 1, 1);
    }
}
