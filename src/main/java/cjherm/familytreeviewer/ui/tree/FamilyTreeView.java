package cjherm.familytreeviewer.ui.tree;

import cjherm.familytreeviewer.log.Log;
import cjherm.familytreeviewer.model.FamilyTree;
import cjherm.familytreeviewer.model.Sex;
import cjherm.familytreeviewer.model.Person;
import cjherm.familytreeviewer.model.Portrait;
import cjherm.familytreeviewer.texts.Texts;
import cjherm.familytreeviewer.ui.common.BookParts;
import cjherm.familytreeviewer.ui.common.RelativeActions;
import cjherm.familytreeviewer.ui.common.Styles;
import cjherm.familytreeviewer.ui.format.PersonFormat;
import cjherm.familytreeviewer.ui.media.MediaActions;
import javafx.animation.FadeTransition;
import javafx.animation.Interpolator;
import javafx.animation.ParallelTransition;
import javafx.animation.SequentialTransition;
import javafx.animation.Animation;
import javafx.animation.TranslateTransition;
import javafx.application.Platform;
import javafx.geometry.BoundingBox;
import javafx.geometry.Bounds;
import javafx.geometry.Insets;
import javafx.geometry.Point2D;
import javafx.geometry.Pos;
import javafx.scene.Group;
import javafx.scene.Node;
import javafx.scene.control.Button;
import javafx.scene.control.ContextMenu;
import javafx.scene.control.Label;
import javafx.scene.control.Menu;
import javafx.scene.control.MenuButton;
import javafx.scene.control.MenuItem;
import javafx.scene.control.RadioMenuItem;
import javafx.scene.control.SeparatorMenuItem;
import javafx.scene.control.ScrollPane;
import javafx.scene.control.ToggleGroup;
import javafx.scene.control.Tooltip;
import javafx.scene.input.KeyCode;
import javafx.scene.input.KeyEvent;
import javafx.scene.input.MouseButton;
import javafx.scene.input.ScrollEvent;
import javafx.scene.layout.BorderPane;
import javafx.scene.layout.HBox;
import javafx.scene.layout.Pane;
import javafx.scene.layout.Priority;
import javafx.scene.layout.Region;
import javafx.scene.layout.StackPane;
import javafx.scene.layout.VBox;
import javafx.scene.shape.Line;
import javafx.scene.transform.Scale;
import javafx.util.Duration;

import java.util.ArrayList;
import java.util.Collections;
import java.util.HashMap;
import java.util.List;
import java.util.Locale;
import java.util.Map;
import java.util.function.BiConsumer;
import java.util.function.Consumer;

import static cjherm.familytreeviewer.ui.tree.FamilyTreeLayout.CARD_HEIGHT;
import static cjherm.familytreeviewer.ui.tree.FamilyTreeLayout.CARD_WIDTH;
import static cjherm.familytreeviewer.ui.tree.FamilyTreeLayout.ROW_GAP;

/**
 * Family tree view: a person in the centre, their partners next to them, parents and
 * grandparents above, the next older sibling on the left and the next younger on the right,
 * the children (per partnership) and grandchildren below, all connected by lines. Clicking
 * another person puts them in the centre.
 * <p>
 * The tree may be larger than the window; after every rebuild it scrolls so that the person
 * in the centre is visible. −/+ or the mouse wheel zooms, dragging moves the tree. After a click on a card the old
 * tree slides until the clicked card is in the middle, then it fades into the new tree (user's wish: nothing jumps).
 * <p>
 * "Family tree" page of the main window: follows the selected person, a click selects the person.
 */
public class FamilyTreeView extends BorderPane {

    /** Height of the oval portrait on a card; width in passport format. */
    private static final double PORTRAIT_HEIGHT = 54;
    private static final double PORTRAIT_WIDTH = Math.round(PORTRAIT_HEIGHT * Portrait.ASPECT);

    private static final double MARGIN = 30;
    /** Width of the fades at the edges. */
    private static final double FADE = 90;
    /** Duration of the slide after a click on a card, and of the fade to the new tree after it. */
    private static final Duration GLIDE = Duration.millis(400);
    private static final Duration SWAP = Duration.millis(200);

    private static final double[] ZOOM_LEVELS = {0.3, 0.4, 0.5, 0.6, 0.7, 0.8, 0.9, 1.0, 1.1, 1.25, 1.5, 1.75, 2.0};
    /** Wheel movement for one zoom step (a notch of a mouse wheel is 40). */
    private static final double WHEEL_STEP = 30;
    private static final double MIN_ZOOM = ZOOM_LEVELS[0];
    private static final double MAX_ZOOM = ZOOM_LEVELS[ZOOM_LEVELS.length - 1];

    private final FamilyTree tree;
    private final MediaActions images;
    private final Consumer<Person> jumpTo;
    private final RelativeActions relatives;
    /** In the main window: clicks select the person there, the zoom level is stored. */
    private final boolean embedded;
    private Consumer<Person> onCenterChanged = person -> { };

    /** Holds the tree in coordinates relative to the person (x = 0 is their centre). */
    private final Group content = new Group();
    private final Pane canvas = new Pane(content);
    private final Scale scale = new Scale(1, 1, 0, 0);
    private final StackPane holder;
    /** "No persons yet", centred while the chronicle is empty. */
    private final Label emptyNotice = Styles.emptyChronicle(Texts.get("emptyChronicle.text"));
    private final ScrollPane scroll;
    /** Fades at the edges behind which parts of the tree still lie (left, right, top, bottom). */
    private final Region[] fades = new Region[4];
    private final Pane fadeLayer = new Pane();

    private final Button showInMain = new Button(Texts.get("tree.showInMain"));
    private final Label zoomLabel = new Label();
    private double zoom;
    /** Wheel movement since the last zoom step; touchpads send many small ones. */
    private double wheelSum;
    /** Ancestor and descendant generations shown (see {@link FamilyTreeLayout#of(Person, int, int)}). */
    private int up = FamilyTreeLayout.DEFAULT_UP;
    private int down = FamilyTreeLayout.DEFAULT_DOWN;
    private final ToggleGroup upChoice = new ToggleGroup();
    private final ToggleGroup downChoice = new ToggleGroup();
    private BiConsumer<Integer, Integer> onGenerationsChanged = (u, d) -> { };

    /** ID of the person in the centre, or {@code null}. */
    private String centerId;
    /** Card of the person in the centre (to scroll to). */
    private Node centerCard;
    /**
     * Area of person, parents and children (coordinates as in {@link #content}); fully visible
     * when zooming automatically, grandparents and grandchildren only cut off.
     */
    private double focusMinX;
    private double focusMaxX;
    private double focusMinY;
    private double focusMaxY;
    /** Choose the zoom automatically; off as soon as the user zooms by hand, on again for the next person. */
    private boolean autoZoom = true;
    private boolean autoFitPending;
    /** The glide running after a click, or {@code null}. */
    private Animation glide;
    private double minX;
    private double maxX;
    private double maxY;

    /**
     * @param jumpTo    shows a person in the main window
     * @param relatives adding relatives (context menu, missing parents) and deleting persons
     * @param embedded  {@code true} for the view in the main window
     */
    public FamilyTreeView(FamilyTree tree, MediaActions images, Consumer<Person> jumpTo, RelativeActions relatives,
                          boolean embedded) {
        this.tree = tree;
        this.images = images;
        this.jumpTo = jumpTo;
        this.relatives = relatives;
        this.embedded = embedded;
        this.zoom = 1.0;

        showInMain.setTooltip(new Tooltip(Texts.get("tree.showInMainTooltip")));
        showInMain.setOnAction(e -> {
            Person person = center();
            if (person != null) {
                jumpTo.accept(person);
            }
        });

        Button zoomOut = new Button("−");
        zoomOut.setTooltip(new Tooltip(Texts.get("tree.zoomOut")));
        zoomOut.setOnAction(e -> zoomStep(-1));
        Button auto = new Button(Texts.get("tree.auto"));
        auto.setTooltip(new Tooltip(Texts.get("tree.autoTooltip")));
        auto.setOnAction(e -> {
            autoZoom = true;
            autoFit();
        });
        Button zoomIn = new Button("+");
        zoomIn.setTooltip(new Tooltip(Texts.get("tree.zoomIn")));
        zoomIn.setOnAction(e -> zoomStep(1));
        Button fit = new Button(Texts.get("tree.fit"));
        fit.setTooltip(new Tooltip(Texts.get("tree.fitTooltip")));
        fit.setOnAction(e -> fitToWindow());
        zoomLabel.setMinWidth(48);
        zoomLabel.setAlignment(Pos.CENTER);
        Tooltip.install(zoomLabel, new Tooltip(Texts.get("tree.zoomLabelTooltip")));
        zoomLabel.setOnMouseClicked(e -> {
            if (e.getClickCount() == 2) {
                manualZoom(1.0);
            }
        });

        Region spacer = new Region();
        HBox.setHgrow(spacer, Priority.ALWAYS);
        HBox zoomBar = Styles.style(new HBox(4, zoomOut, zoomLabel, zoomIn, auto, fit), "zoom-bar");
        zoomBar.setAlignment(Pos.CENTER);
        HBox header = new HBox(8, BookParts.pageTitle(Texts.get("page.tree")), spacer, generationsButton(), zoomBar);
        if (!embedded) {
            header.getChildren().add(showInMain);
            HBox.setMargin(showInMain, new Insets(0, 0, 0, 16));
        }
        header.setAlignment(Pos.CENTER_LEFT);
        Styles.style(header, "page-header");
        VBox top = new VBox(header, BookParts.ornament());

        canvas.getTransforms().add(scale);
        emptyNotice.setVisible(false);
        holder = new StackPane(new Group(canvas), emptyNotice); // centres the tree when the window is larger
        scroll = new ScrollPane(holder);
        scroll.setFitToWidth(true);
        scroll.setFitToHeight(true);
        scroll.setPannable(true);
        Styles.style(scroll, "family-tree");
        scroll.addEventFilter(ScrollEvent.SCROLL, e -> {
            // Shift+wheel has only a deltaX and scrolls sideways as usual
            if (e.getDeltaY() != 0) {
                wheelSum += e.getDeltaY();
                if (Math.abs(wheelSum) >= WHEEL_STEP) {
                    zoomAt(nextZoom(wheelSum > 0 ? 1 : -1), e.getSceneX(), e.getSceneY());
                    wheelSum = 0;
                }
                e.consume();
            }
        });

        String[] sides = {"left", "right", "top", "bottom"};
        for (int i = 0; i < fades.length; i++) {
            fades[i] = Styles.style(Styles.style(new Region(), "family-tree-fade"), sides[i]);
            fades[i].setManaged(false);
        }
        fadeLayer.getChildren().addAll(fades);
        fadeLayer.setMouseTransparent(true);
        fadeLayer.setPickOnBounds(false);
        scroll.hvalueProperty().addListener(o -> updateFades());
        scroll.vvalueProperty().addListener(o -> updateFades());
        scroll.viewportBoundsProperty().addListener(o -> updateFades());
        holder.widthProperty().addListener(o -> updateFades());
        holder.heightProperty().addListener(o -> updateFades());
        // window size changed: fit again (not for scroll bars, otherwise an endless loop)
        scroll.widthProperty().addListener(o -> {
            if (autoZoom) {
                autoFit();
            }
        });
        scroll.heightProperty().addListener(o -> {
            if (autoZoom) {
                autoFit();
            }
        });

        setTop(top);
        setCenter(new StackPane(scroll, fadeLayer));
        addEventHandler(KeyEvent.KEY_PRESSED, e -> {
            if (e.isShortcutDown()) {
                switch (e.getCode()) {
                    case PLUS, ADD, EQUALS -> zoomStep(1);
                    case MINUS, SUBTRACT -> zoomStep(-1);
                    case DIGIT0, NUMPAD0 -> manualZoom(1.0);
                    default -> {
                        return;
                    }
                }
                e.consume();
            }
        });
        updateZoomLabel();
    }

    /**
     * "Generations": how many generations of ancestors (parents … 3rd great-grandparents) and descendants
     * (children … 2nd great-grandchildren) are shown.
     */
    private MenuButton generationsButton() {
        Menu ancestors = new Menu(Texts.get("tree.generations.up"));
        for (int i = 1; i <= FamilyTreeLayout.MAX_UP; i++) {
            ancestors.getItems().add(generationItem("tree.generations.up." + i, i, upChoice, i == up));
        }
        Menu descendants = new Menu(Texts.get("tree.generations.down"));
        for (int i = 1; i <= FamilyTreeLayout.MAX_DOWN; i++) {
            descendants.getItems().add(generationItem("tree.generations.down." + i, i, downChoice, i == down));
        }
        MenuButton button = new MenuButton(Texts.get("tree.generations"), null, ancestors, descendants);
        button.setTooltip(new Tooltip(Texts.get("tree.generationsTooltip")));
        button.setFocusTraversable(false);
        upChoice.selectedToggleProperty().addListener((o, old, now) -> generationsChosen());
        downChoice.selectedToggleProperty().addListener((o, old, now) -> generationsChosen());
        return button;
    }

    private static RadioMenuItem generationItem(String key, int count, ToggleGroup group, boolean selected) {
        RadioMenuItem item = new RadioMenuItem(Texts.get(key));
        item.setUserData(count);
        item.setToggleGroup(group);
        item.setSelected(selected);
        return item;
    }

    private void generationsChosen() {
        int newUp = upChoice.getSelectedToggle() == null ? up : (int) upChoice.getSelectedToggle().getUserData();
        int newDown = downChoice.getSelectedToggle() == null ? down
                : (int) downChoice.getSelectedToggle().getUserData();
        if (newUp == up && newDown == down) {
            return;
        }
        up = newUp;
        down = newDown;
        Log.info("ui", "Family tree generations: " + up + " up, " + down + " down");
        onGenerationsChanged.accept(up, down);
        autoZoom = true;
        render();
    }

    /**
     * Shows {@code up} ancestor and {@code down} descendant generations (clamped to the allowed range), e.g. the ones
     * remembered; call it before showing a person (it does not rebuild or report a change).
     */
    public void setGenerations(int up, int down) {
        this.up = Math.max(1, Math.min(FamilyTreeLayout.MAX_UP, up));
        this.down = Math.max(1, Math.min(FamilyTreeLayout.MAX_DOWN, down));
        selectGeneration(upChoice, this.up);
        selectGeneration(downChoice, this.down);
    }

    private static void selectGeneration(ToggleGroup group, int count) {
        group.getToggles().stream().filter(t -> (int) t.getUserData() == count).findFirst()
                .ifPresent(t -> t.setSelected(true));
    }

    /** Called when the user chooses other generations (ancestors, descendants), e.g. to remember them. */
    public void setOnGenerationsChanged(BiConsumer<Integer, Integer> onGenerationsChanged) {
        this.onGenerationsChanged = onGenerationsChanged;
    }

    /** Called after every rebuild with the person in the centre (or {@code null}). */
    void setOnCenterChanged(Consumer<Person> onCenterChanged) {
        this.onCenterChanged = onCenterChanged;
    }

    /**
     * Puts the person in the centre. If they are already there, nothing happens (rebuild:
     * {@link #refresh()}); {@code null} shows "No person selected."
     */
    public void show(Person person) {
        if (person == null) {
            centerId = null;
            render();
        } else if (!person.getId().equals(centerId)) {
            showPerson(person);
        }
    }

    /** Rebuilds, e.g. after persons or portraits were changed. */
    public void refresh() {
        render();
    }

    private Person center() {
        return centerId == null ? null : tree.getPerson(centerId);
    }

    private void showPerson(Person person) {
        if (person.getId().equals(centerId)) {
            return;
        }
        centerId = person.getId();
        autoZoom = true;
        render();
    }

    /** Click on a card: person into the centre (gliding there), in the main window also select them there. */
    private void navigate(Person person) {
        if (person.getId().equals(centerId)) {
            return;
        }
        Map<Node, Point2D> before = new HashMap<>();
        Point2D clicked = null;
        for (Node node : content.getChildren()) {
            Point2D at = node.localToScene(0, 0);
            before.put(node, at);
            if (person.getId().equals(node.getUserData())) {
                clicked = at;
            }
        }
        showPerson(person);
        glide(before, clicked);
        if (embedded) {
            jumpTo.accept(person);
        }
    }

    /**
     * Slides the old picture as a whole until the clicked card is where the person will be in the new tree, then
     * fades over to the new tree (user's wish: the tree only moves, nothing else).
     *
     * @param clicked where the clicked card was (scene coordinates)
     */
    private void glide(Map<Node, Point2D> before, Point2D clicked) {
        if (clicked == null || centerCard == null || getScene() == null) {
            return;
        }
        // final zoom and scroll position now instead of later, so the target is known
        if (autoZoom) {
            fitNow();
        }
        centerNow();
        Point2D slide = centerCard.localToScene(0, 0).subtract(clicked).multiply(1 / zoom);
        List<Node> fresh = new ArrayList<>(content.getChildren());
        fresh.forEach(node -> node.setOpacity(0));
        List<Node> old = new ArrayList<>(before.keySet());
        ParallelTransition sliding = new ParallelTransition();
        for (Node node : old) {
            node.setTranslateX(0);
            node.setTranslateY(0);
            node.setOpacity(1);
            node.setMouseTransparent(true);
            content.getChildren().add(node);
            Point2D start = before.get(node).subtract(node.localToScene(0, 0)).multiply(1 / zoom);
            sliding.getChildren().add(move(node, start, start.add(slide)));
        }
        ParallelTransition swap = new ParallelTransition();
        old.forEach(node -> swap.getChildren().add(fade(node, 1, 0)));
        fresh.forEach(node -> swap.getChildren().add(fade(node, 0, 1)));
        // the fades set the opacity at once: start values again for the slide
        fresh.forEach(node -> node.setOpacity(0));
        old.forEach(node -> node.setOpacity(1));
        SequentialTransition all = new SequentialTransition(sliding, swap);
        all.setOnFinished(e -> {
            content.getChildren().removeAll(old);
            content.setMouseTransparent(false);
            glide = null;
        });
        content.setMouseTransparent(true); // no clicks on the invisible new cards meanwhile
        glide = all;
        all.play();
    }

    private static TranslateTransition move(Node node, Point2D from, Point2D to) {
        node.setTranslateX(from.getX());
        node.setTranslateY(from.getY());
        TranslateTransition move = new TranslateTransition(GLIDE, node);
        move.setFromX(from.getX());
        move.setFromY(from.getY());
        move.setToX(to.getX());
        move.setToY(to.getY());
        move.setInterpolator(Interpolator.EASE_BOTH);
        return move;
    }

    private static FadeTransition fade(Node node, double from, double to) {
        node.setOpacity(from);
        FadeTransition fade = new FadeTransition(GLIDE, node);
        fade.setFromValue(from);
        fade.setDuration(SWAP);
        fade.setToValue(to);
        return fade;
    }

    // --- Edges ------------------------------------------------------------------

    /**
     * Places the fades over the edges of the visible area (not over the scroll bars).
     * An edge only fades if something lies behind it, the stronger the more there is.
     */
    private void updateFades() {
        Node viewport = scroll.lookup(".viewport");
        if (viewport == null || viewport.getScene() == null) {
            return;
        }
        Bounds view = fadeLayer.sceneToLocal(viewport.localToScene(viewport.getLayoutBounds()));
        double hiddenX = Math.max(0, holder.getWidth() - view.getWidth());
        double hiddenY = Math.max(0, holder.getHeight() - view.getHeight());
        double left = scroll.getHvalue() * hiddenX;
        double top = scroll.getVvalue() * hiddenY;
        double fadeX = Math.min(FADE, view.getWidth() / 4);
        double fadeY = Math.min(FADE, view.getHeight() / 4);
        place(fades[0], view.getMinX(), view.getMinY(), fadeX, view.getHeight(), left);
        place(fades[1], view.getMaxX() - fadeX, view.getMinY(), fadeX, view.getHeight(), hiddenX - left);
        place(fades[2], view.getMinX(), view.getMinY(), view.getWidth(), fadeY, top);
        place(fades[3], view.getMinX(), view.getMaxY() - fadeY, view.getWidth(), fadeY, hiddenY - top);
    }

    /** @param hidden how many pixels are hidden behind this edge */
    private static void place(Region fade, double x, double y, double width, double height, double hidden) {
        fade.resizeRelocate(x, y, width, height);
        fade.setOpacity(Math.min(1, hidden / FADE));
        fade.setVisible(hidden > 0.5);
    }

    // --- Zoom ------------------------------------------------------------------

    /** Next zoom level up ({@code 1}) or down ({@code -1}). */
    private void zoomStep(int direction) {
        manualZoom(nextZoom(direction));
    }

    private double nextZoom(int direction) {
        double next = zoom;
        if (direction > 0) {
            for (double level : ZOOM_LEVELS) {
                if (level > zoom + 0.001) {
                    next = level;
                    break;
                }
            }
        } else {
            for (int i = ZOOM_LEVELS.length - 1; i >= 0; i--) {
                if (ZOOM_LEVELS[i] < zoom - 0.001) {
                    next = ZOOM_LEVELS[i];
                    break;
                }
            }
        }
        return next;
    }

    /**
     * Zooms by hand around a point of the scene (the mouse pointer): what lies there stays there, as far as the edges
     * of the tree allow.
     */
    private void zoomAt(double value, double sceneX, double sceneY) {
        autoZoom = false;
        Node viewport = scroll.lookup(".viewport");
        if (value == zoom || viewport == null) {
            return;
        }
        Point2D onTree = canvas.sceneToLocal(sceneX, sceneY);
        applyZoom(value);
        scroll.applyCss();
        scroll.layout();
        Point2D target = holder.sceneToLocal(canvas.localToScene(onTree));
        Point2D pointer = viewport.sceneToLocal(sceneX, sceneY);
        Bounds visible = scroll.getViewportBounds();
        scroll.setHvalue(scrollValue(target.getX(), pointer.getX(), holder.getWidth(), visible.getWidth()));
        scroll.setVvalue(scrollValue(target.getY(), pointer.getY(), holder.getHeight(), visible.getHeight()));
        updateFades();
    }

    /** Zoomed by hand: automatic zoom off until the next person. */
    private void manualZoom(double value) {
        autoZoom = false;
        setZoom(value);
    }

    /**
     * Zooms so that person, parents and children are fully visible (also not under the fades
     * at the edge) with about half a row of space above and below: grandparents and
     * grandchildren are then only cut off. At most 100 %.
     */
    private void autoFit() {
        if (autoFitPending) {
            return;
        }
        autoFitPending = true;
        Platform.runLater(() -> {
            autoFitPending = false;
            fitNow();
        });
    }

    /** {@link #autoFit()} at once. */
    private void fitNow() {
        if (centerCard == null || getScene() == null) {
            return;
        }
        scroll.applyCss();
        scroll.layout();
        Bounds viewport = scroll.getViewportBounds();
        if (viewport.getWidth() <= 0 || viewport.getHeight() <= 0) {
            return;
        }
        double fadeX = Math.min(FADE, viewport.getWidth() / 4);
        double fadeY = Math.min(FADE, viewport.getHeight() / 4);
        double width = focusMaxX - focusMinX;
        double height = focusMaxY - focusMinY;
        double byWidth = (viewport.getWidth() - 2 * fadeX) / width;
        // the fades at the top and bottom lie over the cut-off grandparents and grandchildren
        double byHeight = viewport.getHeight() / (height + 2 * (ROW_GAP + CARD_HEIGHT / 2));
        double byFocusHeight = (viewport.getHeight() - 2 * fadeY) / height;
        setZoom(Math.min(1.0, Math.min(byWidth, Math.min(byHeight, byFocusHeight))));
    }

    /** Zooms so that the whole tree fits into the window (at most 100 %). */
    private void fitToWindow() {
        Bounds viewport = scroll.getViewportBounds();
        double width = canvas.getPrefWidth();
        double height = canvas.getPrefHeight();
        if (width <= 0 || height <= 0) {
            return;
        }
        manualZoom(Math.min(1.0, Math.min(viewport.getWidth() / width, viewport.getHeight() / height)));
    }

    private void setZoom(double value) {
        applyZoom(value);
        scrollToCenter();
    }

    private void applyZoom(double value) {
        zoom = Math.max(MIN_ZOOM, Math.min(MAX_ZOOM, value));
        scale.setX(zoom);
        scale.setY(zoom);
        updateZoomLabel();
    }

    private void updateZoomLabel() {
        zoomLabel.setText(Math.round(zoom * 100) + " %");
    }

    /** Scrolls so that person, parents and children are centred in the window. */
    private void scrollToCenter() {
        Platform.runLater(this::centerNow);
    }

    /** {@link #scrollToCenter()} at once. */
    private void centerNow() {
        if (centerCard == null || centerCard.getScene() == null) {
            return;
        }
        scroll.applyCss();
        scroll.layout();
        Bounds card = holder.sceneToLocal(content.localToScene(new BoundingBox(
                focusMinX, focusMinY, focusMaxX - focusMinX, focusMaxY - focusMinY)));
        Bounds viewport = scroll.getViewportBounds();
        scroll.setHvalue(scrollValue(card.getCenterX(), viewport.getWidth() / 2, holder.getWidth(), viewport.getWidth()));
        scroll.setVvalue(scrollValue(card.getCenterY(), viewport.getHeight() / 2, holder.getHeight(), viewport.getHeight()));
        updateFades();
    }

    /** Scroll position that shows the spot {@code target} of the content at {@code offset} in the visible area. */
    private static double scrollValue(double target, double offset, double content, double viewport) {
        if (content <= viewport) {
            return 0;
        }
        return Math.max(0, Math.min(1, (target - offset) / (content - viewport)));
    }

    // --- Layout ----------------------------------------------------------------

    private void render() {
        if (glide != null) {
            glide.stop();
            glide = null;
            content.setMouseTransparent(false);
        }
        content.getChildren().clear();
        centerCard = null;
        focusMinX = Double.MAX_VALUE;
        focusMaxX = -Double.MAX_VALUE;
        focusMinY = Double.MAX_VALUE;
        focusMaxY = -Double.MAX_VALUE;
        minX = 0;
        maxX = 0;
        maxY = 0;
        Person person = center();
        showInMain.setDisable(person == null);
        onCenterChanged.accept(person);
        boolean empty = tree.getPersons().isEmpty();
        emptyNotice.setVisible(empty);
        if (person == null) {
            if (!empty) {
                content.getChildren().add(Styles.placeholder(Texts.get("personView.noPerson")));
            }
            maxX = 300;
            maxY = 80;
            finishLayout();
            return;
        }
        FamilyTreeLayout layout = FamilyTreeLayout.of(person, up, down);
        // lines behind the cards (each line used to be inserted at the front, hence the reverse order)
        List<FamilyTreeLayout.Connector> lines = new ArrayList<>(layout.lines());
        Collections.reverse(lines);
        for (FamilyTreeLayout.Connector c : lines) {
            Line line = Styles.style(new Line(c.x1(), c.y1(), c.x2(), c.y2()), "family-tree-line");
            if (c.dashed()) {
                Styles.style(line, "more");
            }
            content.getChildren().add(line);
        }
        for (FamilyTreeLayout.Card c : layout.cards()) {
            Node card = card(c.person(), roleText(c.role(), c.person()), c.x(), c.y());
            if (c.role() == FamilyTreeLayout.Role.CENTER) {
                centerCard = card;
            }
        }
        for (FamilyTreeLayout.Placeholder p : layout.placeholders()) {
            placeholderCard(p);
        }
        for (FamilyTreeLayout.More m : layout.more()) {
            moreLabel(m);
        }
        minX = layout.minX();
        maxX = layout.maxX();
        maxY = layout.maxY();
        double[] focus = layout.focusBounds();
        focusMinX = focus[0];
        focusMaxX = focus[1];
        focusMinY = focus[2];
        focusMaxY = focus[3];
        finishLayout();
    }

    /** Sets the size of the drawing area and scrolls to the person. */
    private void finishLayout() {
        content.setLayoutX(MARGIN - minX);
        content.setLayoutY(MARGIN);
        double width = maxX - minX + 2 * MARGIN;
        double height = maxY + 2 * MARGIN;
        canvas.setMinSize(width, height);
        canvas.setPrefSize(width, height);
        canvas.setMaxSize(width, height);
        if (autoZoom && centerCard != null) {
            autoFit();
        } else {
            scrollToCenter();
        }
    }

    /** Hint at further siblings that are not shown, below the sibling's card. */
    private void moreLabel(FamilyTreeLayout.More more) {
        String kind = more.older() ? "older" : "younger";
        Label label = Styles.label(Texts.get("tree.more." + kind, more.count()), "family-tree-more");
        label.setTooltip(new Tooltip(Texts.count("tree.moreTooltip." + kind, more.count())));
        label.setPrefWidth(CARD_WIDTH);
        label.setAlignment(Pos.CENTER);
        label.relocate(more.cardX(), more.cardY() + CARD_HEIGHT + 4);
        content.getChildren().add(label);
    }

    /**
     * Landscape card of a person: the portrait on the left, on the right left-aligned name,
     * relationship (left out for the person in the centre) and life dates.
     *
     * @param role e.g. "Father", or {@code null} for the person in the centre
     */
    private Node card(Person person, String role, double x, double y) {
        boolean isCenter = role == null;
        HBox card = new HBox(10);
        card.setAlignment(Pos.CENTER_LEFT);
        Styles.style(card, "family-tree-card");
        if (isCenter) {
            Styles.style(card, "center");
        }
        if (person.isDeceased()) {
            Styles.style(card, "deceased");
        }
        Node portrait = BookParts.medallion(images.plainPortrait(person, PORTRAIT_HEIGHT), PORTRAIT_WIDTH,
                PORTRAIT_HEIGHT, false);

        // one line: a long name ends with "…", the tooltip shows it whole
        Label name = Styles.style(new Label(PersonFormat.fullName(person)), "family-tree-name");
        VBox text = new VBox(1, name);
        text.setAlignment(Pos.CENTER_LEFT);
        text.setMinWidth(0);
        HBox.setHgrow(text, Priority.ALWAYS);
        if (!isCenter) {
            text.getChildren().add(Styles.label(role, "family-tree-role"));
        }
        String span = PersonFormat.lifespan(person);
        if (!span.isEmpty()) {
            text.getChildren().add(Styles.label(span, "family-tree-years"));
        }
        card.getChildren().addAll(portrait, text);

        card.setMinSize(CARD_WIDTH, CARD_HEIGHT);
        card.setPrefSize(CARD_WIDTH, CARD_HEIGHT);
        card.setMaxSize(CARD_WIDTH, CARD_HEIGHT);
        card.relocate(x, y);
        card.setUserData(person.getId()); // finds the card again after a click (glide)

        ContextMenu menu = new ContextMenu();
        if (!embedded) {
            MenuItem show = new MenuItem(Texts.get("tree.showInMain"));
            show.setOnAction(e -> jumpTo.accept(person));
            menu.getItems().addAll(show, new SeparatorMenuItem());
        }
        Menu add = new Menu(Texts.get("tree.add"));
        add.getItems().setAll(RelativeActions.addItems(person, relatives));
        MenuItem delete = new MenuItem(Texts.get("personView.delete"));
        delete.setOnAction(e -> relatives.delete(person));
        menu.getItems().addAll(add, delete);
        card.setOnContextMenuRequested(e -> menu.show(card, e.getScreenX(), e.getScreenY()));
        if (isCenter) {
            Tooltip.install(card, new Tooltip(PersonFormat.nameWithLifespan(person)));
        } else {
            Tooltip.install(card, new Tooltip(Texts.get("tree.cardTooltip", PersonFormat.nameWithLifespan(person))));
            card.setOnMouseClicked(e -> {
                if (e.getButton() == MouseButton.PRIMARY && e.isStillSincePress()) {
                    navigate(person);
                }
            });
        }
        content.getChildren().add(card);
        return card;
    }

    /** Dashed card of a parent or grandparent who is not recorded: only the relationship, e.g. "Mother". */
    private void placeholderCard(FamilyTreeLayout.Placeholder placeholder) {
        String role = switch (placeholder.role()) {
            case FATHER -> Texts.get("personView.father");
            case MOTHER -> Texts.get("personView.mother");
            default -> Texts.get("role." + roleKey(placeholder.role()) + "."
                    + placeholder.sex().name().toLowerCase(Locale.ROOT));
        };
        Label label = Styles.label("+ " + role, "family-tree-placeholder");
        StackPane card = Styles.style(new StackPane(label), "family-tree-card");
        Styles.style(card, "missing");
        card.setMinSize(CARD_WIDTH, CARD_HEIGHT);
        card.setPrefSize(CARD_WIDTH, CARD_HEIGHT);
        card.setMaxSize(CARD_WIDTH, CARD_HEIGHT);
        card.relocate(placeholder.x(), placeholder.y());
        // a click adds exactly this person
        FamilyTree.Relation relation = placeholder.sex() == Sex.MALE ? FamilyTree.Relation.FATHER
                : FamilyTree.Relation.MOTHER;
        Person child = placeholder.child();
        Tooltip.install(card, new Tooltip(Texts.get("tree.addParent." + relation.name().toLowerCase(Locale.ROOT),
                PersonFormat.fullName(child))));
        card.setOnMouseClicked(e -> {
            if (e.getButton() == MouseButton.PRIMARY && e.isStillSincePress()) {
                relatives.add(child, relation);
            }
        });
        content.getChildren().add(card);
    }

    // --- Roles ----------------------------------------------------------------

    /** Relationship text, {@code null} for the person in the centre. */
    private static String roleText(FamilyTreeLayout.Role role, Person person) {
        return switch (role) {
            case CENTER -> null;
            case FATHER -> Texts.get("personView.father");
            case MOTHER -> Texts.get("personView.mother");
            default -> Texts.get("role." + roleKey(role) + "." + person.getSex().name().toLowerCase(Locale.ROOT));
        };
    }

    /** The {@code <kind>} of the text key {@code role.<kind>.<male|female|unknown>}. */
    private static String roleKey(FamilyTreeLayout.Role role) {
        return switch (role) {
            case CENTER, FATHER, MOTHER -> throw new IllegalArgumentException("No role text key: " + role);
            case GRANDPARENT -> "grandparent";
            case GREAT_GRANDPARENT -> "greatGrandparent";
            case GREAT2_GRANDPARENT -> "great2Grandparent";
            case GREAT3_GRANDPARENT -> "great3Grandparent";
            case PARENT_IN_LAW -> "parentInLaw";
            case OLDER_SIBLING -> "olderSibling";
            case YOUNGER_SIBLING -> "youngerSibling";
            case PARTNER -> "partner";
            case SPOUSE -> "spouse";
            case EX_PARTNER -> "exPartner";
            case EX_SPOUSE -> "exSpouse";
            case CHILD -> "child";
            case GRANDCHILD -> "grandchild";
            case GREAT_GRANDCHILD -> "greatGrandchild";
            case GREAT2_GRANDCHILD -> "great2Grandchild";
        };
    }
}
