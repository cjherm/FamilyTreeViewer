package cjherm.familytreeviewer.ui.help;

import cjherm.familytreeviewer.log.Log;
import cjherm.familytreeviewer.texts.Texts;
import cjherm.familytreeviewer.ui.common.BookParts;
import cjherm.familytreeviewer.ui.common.Styles;
import javafx.application.Platform;
import javafx.geometry.Insets;
import javafx.geometry.Pos;
import javafx.geometry.Rectangle2D;
import javafx.scene.Node;
import javafx.scene.Scene;
import javafx.scene.control.Button;
import javafx.scene.control.Hyperlink;
import javafx.scene.control.Label;
import javafx.scene.control.ScrollPane;
import javafx.scene.control.TextField;
import javafx.scene.control.ToggleButton;
import javafx.scene.control.ToggleGroup;
import javafx.scene.input.KeyCode;
import javafx.scene.input.KeyEvent;
import javafx.scene.layout.BorderPane;
import javafx.scene.layout.HBox;
import javafx.scene.layout.Priority;
import javafx.scene.layout.Region;
import javafx.scene.layout.VBox;
import javafx.scene.text.Text;
import javafx.scene.text.TextFlow;
import javafx.stage.Screen;
import javafx.stage.Stage;
import javafx.stage.Window;

import java.util.ArrayDeque;
import java.util.Deque;
import java.util.HashMap;
import java.util.List;
import java.util.Map;

/**
 * The window of the manual: contents (or search results) on the left, one chapter on the right. There is only one; it
 * stays open next to the program, so it can be read while trying things out. It belongs to the window it was opened
 * from; a modal dialog would block it, so it then moves over to the dialog and back afterwards ({@link #follow}).
 */
final class ManualWindow {

    private static final double WIDTH = 900;
    private static final double HEIGHT = 760;
    private static final double MIN_WIDTH = 640;
    private static final double CONTENTS_WIDTH = 240;

    private static ManualWindow open;

    private final Manual manual = Manual.load();
    private final Scene scene;
    private final TextField search = new TextField();
    private final Button back = new Button(Texts.get("manual.back"));
    private final VBox contents = new VBox(2);
    private final VBox chapterBox = Styles.style(new VBox(18), "manual-chapter");
    private final ScrollPane chapterScroll = new ScrollPane(chapterBox);
    private final Map<String, ToggleButton> partButtons = new HashMap<>();
    /** IDs shown before, the last one on top. */
    private final Deque<String> history = new ArrayDeque<>();

    private Stage stage;
    private Manual.Place shown;

    private ManualWindow() {
        search.setPromptText(Texts.get("manual.search"));
        search.setPrefColumnCount(16);
        search.textProperty().addListener((obs, old, text) -> showContents());
        back.setOnAction(e -> {
            String previous = history.pop();
            manual.find(previous).ifPresent(this::display);
        });

        HBox parts = new HBox(6);
        ToggleGroup group = new ToggleGroup();
        for (Manual.Part part : manual.parts()) {
            ToggleButton button = new ToggleButton(Texts.get("manual.part." + part.name()));
            button.setToggleGroup(group);
            button.setOnAction(e -> {
                button.setSelected(true); // a click on the open part does not switch it off
                search.clear();
                go(part.chapters().get(0).id());
            });
            partButtons.put(part.name(), button);
            parts.getChildren().add(button);
        }
        Region gap = new Region();
        HBox.setHgrow(gap, Priority.ALWAYS);
        HBox bar = new HBox(10, back, parts, gap, search);
        bar.setAlignment(Pos.CENTER_LEFT);
        bar.setPadding(new Insets(12, 18, 12, 18));
        if (manual.parts().size() < 2) {
            parts.setVisible(false);
            parts.setManaged(false);
        }

        contents.setPadding(new Insets(4, 8, 14, 18));
        ScrollPane contentsScroll = new ScrollPane(contents);
        contentsScroll.setFitToWidth(true);
        contentsScroll.setHbarPolicy(ScrollPane.ScrollBarPolicy.NEVER);
        contentsScroll.setPrefWidth(CONTENTS_WIDTH);
        contentsScroll.setMinWidth(CONTENTS_WIDTH);
        chapterScroll.setFitToWidth(true);
        chapterScroll.setHbarPolicy(ScrollPane.ScrollBarPolicy.NEVER);

        BorderPane root = Styles.style(new BorderPane(chapterScroll), "manual");
        root.setTop(new VBox(BookParts.dialogHeader(null, Texts.get("manual.title"), null), bar));
        root.setLeft(contentsScroll);
        scene = new Scene(root, WIDTH, HEIGHT);
        scene.addEventFilter(KeyEvent.KEY_PRESSED, e -> {
            if (e.getCode() == KeyCode.ESCAPE) {
                e.consume();
                if (search.getText().isEmpty()) {
                    closeByUser();
                } else {
                    search.clear();
                }
            }
        });
    }

    // --- Window --------------------------------------------------------------------

    /** @param id entry to show; {@code null} for the beginning, or the last page if the manual is open */
    static void show(Window owner, String id) {
        boolean isNew = open == null;
        if (isNew) {
            open = new ManualWindow();
        }
        ManualWindow window = open;
        if (window.stage == null || window.stage.getOwner() != owner) {
            window.attach(owner);
        }
        window.stage.setIconified(false);
        window.stage.toFront();
        window.stage.requestFocus();
        if (id != null) {
            if (window.manual.find(id).isEmpty()) {
                Log.warn("ui", "No entry in the manual: " + id);
            }
            window.search.clear();
            window.go(id);
        }
        if (window.shown == null) {
            window.go(window.manual.parts().get(0).chapters().get(0).id());
        }
    }

    /** A window with help opens: an open manual moves over to it, otherwise a modal window would block it. */
    static void follow(Window window) {
        Platform.runLater(() -> {
            if (open != null && window.isShowing() && window != open.stage && window != open.stage.getOwner()) {
                open.attach(window);
                window.requestFocus();
            }
        });
    }

    /** Shows the manual as a window of {@code owner}, at the place it had. An existing window cannot change its owner. */
    private void attach(Window owner) {
        Stage old = stage;
        Stage next = new Stage();
        next.initOwner(owner);
        next.setTitle(Texts.get("manual.title"));
        next.setMinWidth(MIN_WIDTH);
        next.setMinHeight(420);
        if (old == null) {
            Rectangle2D screen = screenOf(owner);
            double height = Math.min(HEIGHT, screen.getHeight() - 40);
            // on a small screen at most half of it, so the program stays visible next to it
            double width = Math.max(MIN_WIDTH, Math.min(WIDTH, screen.getWidth() / 2));
            next.setWidth(width);
            next.setHeight(height);
            next.setX(screen.getMaxX() - width - 10);
            next.setY(screen.getMinY() + (screen.getHeight() - height) / 2);
        } else {
            next.setX(old.getX());
            next.setY(old.getY());
            next.setWidth(old.getWidth());
            next.setHeight(old.getHeight());
            old.setOnHidden(null);
            old.hide();
            old.setScene(null);
        }
        stage = next;
        next.setScene(scene);
        next.setOnCloseRequest(e -> {
            e.consume();
            closeByUser();
        });
        next.setOnHidden(e -> ownerClosed(owner));
        next.show();
    }

    private static Rectangle2D screenOf(Window window) {
        List<Screen> screens = Screen.getScreensForRectangle(window.getX() + window.getWidth() / 2,
                window.getY() + window.getHeight() / 2, 1, 1);
        return (screens.isEmpty() ? Screen.getPrimary() : screens.get(0)).getVisualBounds();
    }

    private void closeByUser() {
        open = null;
        stage.setOnHidden(null);
        stage.hide();
    }

    /** The owner took the manual along when it closed: it goes back to the window below, if there is one. */
    private void ownerClosed(Window owner) {
        Platform.runLater(() -> {
            Window below = owner instanceof Stage dialog ? dialog.getOwner() : null;
            if (open != this || stage.isShowing()) {
                return;
            }
            if (below != null && below.isShowing()) {
                attach(below);
                below.requestFocus();
            } else {
                open = null;
            }
        });
    }

    // --- Content -------------------------------------------------------------------

    /** Shows an entry and remembers the one before for "Back". */
    private void go(String id) {
        manual.find(id).ifPresent(place -> {
            if (shown != null && !shown.section().id().equals(id)) {
                history.push(shown.section().id());
            }
            display(place);
        });
    }

    private void display(Manual.Place place) {
        Log.debug("ui", "Manual: " + place.section().id());
        shown = place;
        back.setDisable(history.isEmpty());
        partButtons.get(place.part().name()).setSelected(true);
        showContents();
        chapterBox.getChildren().clear();
        Node target = null;
        for (Manual.Section section : place.chapter().sections()) {
            boolean intro = section.id().equals(place.chapter().id());
            VBox box = section(section, intro);
            if (section.id().equals(place.section().id()) && !intro) {
                target = Styles.style(box, "found");
            }
            chapterBox.getChildren().add(box);
        }
        scrollTo(target);
    }

    /** @param target section to show at the top, or {@code null} for the beginning of the chapter */
    private void scrollTo(Node target) {
        chapterScroll.setVvalue(0);
        if (target != null) {
            Platform.runLater(() -> {
                chapterScroll.applyCss();
                chapterScroll.layout();
                double hidden = chapterBox.getHeight() - chapterScroll.getViewportBounds().getHeight();
                if (hidden > 0) {
                    chapterScroll.setVvalue(Math.min(1, (target.getBoundsInParent().getMinY() - 10) / hidden));
                }
            });
        }
    }

    private void showContents() {
        contents.getChildren().clear();
        if (!search.getText().isBlank()) {
            List<Manual.Place> found = manual.search(search.getText());
            if (found.isEmpty()) {
                contents.getChildren().add(Styles.placeholder(Texts.get("manual.nothingFound")));
            }
            for (Manual.Place place : found) {
                boolean intro = place.section().id().equals(place.chapter().id());
                contents.getChildren().add(contentsLink(place.section(), intro ? place.section().title()
                        : place.chapter().title() + " – " + place.section().title(), false));
            }
            return;
        }
        if (shown == null) {
            return;
        }
        for (Manual.Chapter chapter : shown.part().chapters()) {
            contents.getChildren().add(contentsLink(chapter.sections().get(0), chapter.title(), true));
            if (chapter == shown.chapter()) {
                chapter.sections().stream().skip(1).forEach(section ->
                        contents.getChildren().add(contentsLink(section, section.title(), false)));
            }
        }
    }

    private Node contentsLink(Manual.Section section, String title, boolean chapter) {
        Hyperlink link = Styles.style(new Hyperlink(title), chapter ? "manual-contents-chapter" : "manual-contents");
        link.setWrapText(true);
        link.setMinHeight(Region.USE_PREF_SIZE);
        if (shown != null && section.id().equals(shown.section().id())) {
            Styles.style(link, "current");
        }
        link.setOnAction(e -> go(section.id()));
        return link;
    }

    private VBox section(Manual.Section section, boolean intro) {
        Label title = intro ? BookParts.pageTitle(section.title()) : Styles.label(section.title(), "section-title");
        title.setWrapText(true);
        title.setMinHeight(Region.USE_PREF_SIZE);
        VBox box = Styles.style(new VBox(8, title), "manual-section");
        int step = 0;
        for (Manual.Block block : section.blocks()) {
            step = block.type() == Manual.BlockType.STEP ? step + 1 : 0;
            box.getChildren().add(block(block, step));
        }
        return box;
    }

    private Node block(Manual.Block block, int step) {
        TextFlow text = Styles.style(new TextFlow(), "manual-text");
        for (Manual.Span span : block.spans()) {
            text.getChildren().add(span(span));
        }
        return switch (block.type()) {
            case TEXT -> text;
            case TIP -> Styles.style(new VBox(text), "manual-tip");
            case STEP -> marked(Styles.label(String.valueOf(step), "manual-step"), text);
            case BULLET -> marked(Styles.label("•", "manual-bullet"), text);
        };
    }

    private static Node marked(Label mark, TextFlow text) {
        mark.setMinWidth(Region.USE_PREF_SIZE);
        text.setMinWidth(0);
        HBox.setHgrow(text, Priority.ALWAYS);
        HBox row = new HBox(10, mark, text);
        row.setAlignment(Pos.TOP_LEFT);
        return row;
    }

    private Node span(Manual.Span span) {
        if (span.type() == Manual.SpanType.LINK) {
            Hyperlink link = Styles.style(new Hyperlink(span.text()), "manual-link");
            link.setOnAction(e -> go(span.target()));
            return link;
        }
        Text text = Styles.style(new Text(span.text()), "manual-words");
        return switch (span.type()) {
            case BOLD -> Styles.style(text, "strong");
            case LABEL -> Styles.style(text, "on-screen");
            default -> text;
        };
    }
}
