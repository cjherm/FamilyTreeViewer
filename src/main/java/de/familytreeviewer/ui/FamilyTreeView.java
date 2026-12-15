package de.familytreeviewer.ui;

import de.familytreeviewer.model.FamilyCircle;
import de.familytreeviewer.model.FamilyTree;
import de.familytreeviewer.model.Person;
import javafx.application.Platform;
import javafx.geometry.BoundingBox;
import javafx.geometry.Bounds;
import javafx.geometry.Insets;
import javafx.geometry.Pos;
import javafx.scene.Group;
import javafx.scene.Node;
import javafx.scene.control.Button;
import javafx.scene.control.ContextMenu;
import javafx.scene.control.Label;
import javafx.scene.control.MenuItem;
import javafx.scene.control.ScrollPane;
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
import javafx.scene.text.TextAlignment;
import javafx.scene.transform.Scale;

import java.util.ArrayList;
import java.util.Comparator;
import java.util.List;
import java.util.function.Consumer;

/**
 * Stammbaum-Ansicht: eine Person in der Mitte, daneben ihre Partner, darüber Eltern und
 * Großeltern, links das nächstältere und rechts das nächstjüngere Geschwister,
 * darunter die Kinder (je Partnerschaft) und die Enkel – jeweils mit Linien
 * verbunden. Ein Klick auf eine andere Person stellt diese in die Mitte.
 * <p>
 * Der Baum darf größer als das Fenster sein; nach jedem Aufbau wird so gescrollt, dass die
 * Person in der Mitte zu sehen ist. Mit −/+ (bzw. Strg+Mausrad) wird gezoomt.
 * <p>
 * Wird links im Hauptfenster gezeigt (dort folgt sie der gewählten Person und ein Klick wählt
 * die Person auch im Hauptfenster aus) und im eigenen Fenster {@link FamilyTreeWindow}.
 */
class FamilyTreeView extends BorderPane {

    /** Alle Karten sind gleich groß; die Person in der Mitte ist nur durch den Rahmen hervorgehoben. */
    private static final double CARD_WIDTH = 225;
    private static final double CARD_HEIGHT = 90;
    private static final double PORTRAIT_HEIGHT = 76;

    private static final double MARGIN = 30;
    /** Abstand zwischen der Person (bzw. dem äußersten Partner) und den Geschwistern. */
    private static final double SIBLING_GAP = 60;
    private static final double PARTNER_GAP = 40;
    private static final double PARENT_GAP = 40;
    private static final double CHILD_GAP = 20;
    /** Mindestabstand zwischen Gruppen (Großelternpaare, Kinder verschiedener Partner). */
    private static final double GROUP_GAP = 40;
    /** Abstand zwischen den Generationen; die Verbindungslinien laufen dazwischen. */
    private static final double ROW_GAP = 60;
    /** Länge der gestrichelten Linie, die auf weitere Geschwister hinweist. */
    private static final double MORE_STUB = 30;
    /** Breite der Verläufe an den Rändern. */
    private static final double FADE = 90;

    private static final double[] ZOOM_LEVELS = {0.3, 0.4, 0.5, 0.6, 0.7, 0.8, 0.9, 1.0, 1.1, 1.25, 1.5, 1.75, 2.0};
    private static final double MIN_ZOOM = ZOOM_LEVELS[0];
    private static final double MAX_ZOOM = ZOOM_LEVELS[ZOOM_LEVELS.length - 1];

    private final FamilyTree tree;
    private final ImageActions images;
    private final Consumer<Person> jumpTo;
    /** Im Hauptfenster: Klicks wählen die Person dort aus, die Zoomstufe wird gespeichert. */
    private final boolean embedded;
    private Consumer<Person> onCenterChanged = person -> { };

    /** Enthält den Baum in Koordinaten relativ zur Person (x = 0 ist ihre Mitte). */
    private final Group content = new Group();
    private final Pane canvas = new Pane(content);
    private final Scale scale = new Scale(1, 1, 0, 0);
    private final StackPane holder;
    private final ScrollPane scroll;
    /** Verläufe an den Rändern, hinter denen noch Teile des Baums liegen (links, rechts, oben, unten). */
    private final Region[] fades = new Region[4];
    private final Pane fadeLayer = new Pane();

    private final Button showInMain = new Button("Im Personenfenster zeigen");
    private final Label zoomLabel = new Label();
    private double zoom;

    /** ID der Person in der Mitte, oder {@code null}. */
    private String centerId;
    /** Karte der Person in der Mitte (zum Hinscrollen). */
    private Node centerCard;
    /**
     * Bereich aus Person, Eltern und Kindern (Koordinaten wie {@link #content}); beim
     * automatischen Zoomen ganz sichtbar, Großeltern und Enkel nur angeschnitten.
     */
    private double focusMinX;
    private double focusMaxX;
    private double focusMinY;
    private double focusMaxY;
    /** Zoom automatisch wählen; aus, sobald von Hand gezoomt wird, wieder an bei der nächsten Person. */
    private boolean autoZoom = true;
    private boolean autoFitPending;
    private double minX;
    private double maxX;
    private double maxY;

    /**
     * @param jumpTo   zeigt eine Person im Hauptfenster an
     * @param embedded {@code true} für die Ansicht im Hauptfenster
     */
    FamilyTreeView(FamilyTree tree, ImageActions images, Consumer<Person> jumpTo, boolean embedded) {
        this.tree = tree;
        this.images = images;
        this.jumpTo = jumpTo;
        this.embedded = embedded;
        this.zoom = 1.0;

        showInMain.setTooltip(new Tooltip("Die Person in der Mitte im Hauptfenster anzeigen"));
        showInMain.setOnAction(e -> {
            Person person = center();
            if (person != null) {
                jumpTo.accept(person);
            }
        });

        Button zoomOut = new Button("−");
        zoomOut.setTooltip(new Tooltip("Verkleinern (Strg+Minus, Strg+Mausrad)"));
        zoomOut.setOnAction(e -> zoomStep(-1));
        Button auto = new Button("Auto");
        auto.setTooltip(new Tooltip("Automatisch zoomen: Eltern und Kinder ganz sichtbar, "
                + "Großeltern und Enkel angeschnitten"));
        auto.setOnAction(e -> {
            autoZoom = true;
            autoFit();
        });
        Button zoomIn = new Button("+");
        zoomIn.setTooltip(new Tooltip("Vergrößern (Strg+Plus, Strg+Mausrad)"));
        zoomIn.setOnAction(e -> zoomStep(1));
        Button fit = new Button("Einpassen");
        fit.setTooltip(new Tooltip("Den ganzen Stammbaum ins Fenster einpassen"));
        fit.setOnAction(e -> fitToWindow());
        zoomLabel.setMinWidth(48);
        zoomLabel.setAlignment(Pos.CENTER);
        Tooltip.install(zoomLabel, new Tooltip("Doppelklick: 100 % (Strg+0)"));
        zoomLabel.setOnMouseClicked(e -> {
            if (e.getClickCount() == 2) {
                manualZoom(1.0);
            }
        });

        Region spacer = new Region();
        HBox.setHgrow(spacer, Priority.ALWAYS);
        HBox top = new HBox(8, spacer, zoomOut, zoomLabel, zoomIn, auto, fit);
        if (!embedded) {
            top.getChildren().add(showInMain);
            HBox.setMargin(showInMain, new Insets(0, 0, 0, 16));
        }
        top.setAlignment(Pos.CENTER_LEFT);
        top.setPadding(new Insets(8));

        canvas.getTransforms().add(scale);
        holder = new StackPane(new Group(canvas)); // zentriert den Baum, wenn das Fenster größer ist
        scroll = new ScrollPane(holder);
        scroll.setFitToWidth(true);
        scroll.setFitToHeight(true);
        scroll.setPannable(true);
        Styles.style(scroll, "family-tree");
        scroll.addEventFilter(ScrollEvent.SCROLL, e -> {
            if (e.isControlDown() && e.getDeltaY() != 0) {
                zoomStep(e.getDeltaY() > 0 ? 1 : -1);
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
        // Fenstergröße geändert: neu einpassen (nicht bei Scrollleisten, sonst Endlosschleife)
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

    /** Wird nach jedem Aufbau mit der Person in der Mitte aufgerufen (oder {@code null}). */
    void setOnCenterChanged(Consumer<Person> onCenterChanged) {
        this.onCenterChanged = onCenterChanged;
    }

    /**
     * Stellt die Person in die Mitte. Steht sie schon dort, passiert nichts (neu aufbauen:
     * {@link #refresh()}); {@code null} zeigt „Keine Person ausgewählt“.
     */
    void show(Person person) {
        if (person == null) {
            centerId = null;
            render();
        } else if (!person.getId().equals(centerId)) {
            showPerson(person);
        }
    }

    /** Neu aufbauen, z. B. nachdem Personen oder Porträts geändert wurden. */
    void refresh() {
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

    /** Klick auf eine Karte: Person in die Mitte, im Hauptfenster auch dort auswählen. */
    private void navigate(Person person) {
        showPerson(person);
        if (embedded) {
            jumpTo.accept(person);
        }
    }

    // --- Ränder ------------------------------------------------------------------

    /**
     * Legt die Verläufe über die Ränder des sichtbaren Bereichs (nicht über die Scrollleisten).
     * Ein Rand blendet nur aus, wenn dahinter noch etwas liegt – umso kräftiger, je mehr.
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

    /** @param hidden wie viele Pixel hinter diesem Rand verborgen sind */
    private static void place(Region fade, double x, double y, double width, double height, double hidden) {
        fade.resizeRelocate(x, y, width, height);
        fade.setOpacity(Math.min(1, hidden / FADE));
        fade.setVisible(hidden > 0.5);
    }

    // --- Zoom ------------------------------------------------------------------

    /** Nächste Zoomstufe nach oben ({@code 1}) oder unten ({@code -1}). */
    private void zoomStep(int direction) {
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
        manualZoom(next);
    }

    /** Von Hand gezoomt: automatisches Zoomen bis zur nächsten Person aus. */
    private void manualZoom(double value) {
        autoZoom = false;
        setZoom(value);
    }

    /**
     * Zoomt so, dass Person, Eltern und Kinder ganz zu sehen sind (auch nicht unter den
     * Verläufen am Rand) und darüber bzw. darunter etwa eine halbe Zeile Platz bleibt:
     * Großeltern und Enkel sind dann nur angeschnitten. Höchstens 100 %.
     */
    private void autoFit() {
        if (autoFitPending) {
            return;
        }
        autoFitPending = true;
        Platform.runLater(() -> {
            autoFitPending = false;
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
            // die Verläufe oben und unten liegen über den angeschnittenen Großeltern bzw. Enkeln
            double byHeight = viewport.getHeight() / (height + 2 * (ROW_GAP + CARD_HEIGHT / 2));
            double byFocusHeight = (viewport.getHeight() - 2 * fadeY) / height;
            setZoom(Math.min(1.0, Math.min(byWidth, Math.min(byHeight, byFocusHeight))));
        });
    }

    /** Zoomt so, dass der ganze Baum ins Fenster passt (höchstens 100 %). */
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
        zoom = Math.max(MIN_ZOOM, Math.min(MAX_ZOOM, value));
        scale.setX(zoom);
        scale.setY(zoom);
        updateZoomLabel();
        scrollToCenter();
    }

    private void updateZoomLabel() {
        zoomLabel.setText(Math.round(zoom * 100) + " %");
    }

    /** Scrollt so, dass Person, Eltern und Kinder mittig im Fenster stehen. */
    private void scrollToCenter() {
        Platform.runLater(() -> {
            if (centerCard == null || centerCard.getScene() == null) {
                return;
            }
            scroll.applyCss();
            scroll.layout();
            Bounds card = holder.sceneToLocal(content.localToScene(new BoundingBox(
                    focusMinX, focusMinY, focusMaxX - focusMinX, focusMaxY - focusMinY)));
            Bounds viewport = scroll.getViewportBounds();
            scroll.setHvalue(scrollValue(card.getCenterX(), holder.getWidth(), viewport.getWidth()));
            scroll.setVvalue(scrollValue(card.getCenterY(), holder.getHeight(), viewport.getHeight()));
            updateFades();
        });
    }

    private static double scrollValue(double target, double content, double viewport) {
        if (content <= viewport) {
            return 0;
        }
        return Math.max(0, Math.min(1, (target - viewport / 2) / (content - viewport)));
    }

    // --- Aufbau ----------------------------------------------------------------

    private void render() {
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
        if (person == null) {
            content.getChildren().add(Styles.placeholder("Keine Person ausgewählt."));
            maxX = 300;
            maxY = 40;
            finishLayout();
            return;
        }
        FamilyCircle circle = FamilyCircle.of(person);

        // Zeilen von oben nach unten (x = 0 ist die Mitte der Person)
        List<Person> fatherParents = circle.father() == null ? List.of() : FamilyCircle.grandparents(circle.father());
        List<Person> motherParents = circle.mother() == null ? List.of() : FamilyCircle.grandparents(circle.mother());
        boolean hasGrandparents = !fatherParents.isEmpty() || !motherParents.isEmpty();
        double parentTop = hasGrandparents ? CARD_HEIGHT + ROW_GAP : 0;
        double centerTop = circle.hasParents() ? parentTop + CARD_HEIGHT + ROW_GAP : 0;

        if (circle.hasParents()) {
            parents(circle, fatherParents, motherParents, parentTop, centerTop - ROW_GAP / 2);
        }
        centerCard = card(person, null, -CARD_WIDTH / 2, centerTop, true);
        List<Anchor> anchors = new ArrayList<>();
        double[] edges = partners(circle, centerTop, anchors);
        if (circle.hasParents()) {
            siblings(circle, edges[0], edges[1], centerTop);
        }
        children(anchors, centerTop + CARD_HEIGHT);
        finishLayout();
    }

    /** Größe der Zeichenfläche festlegen und zur Person scrollen. */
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

    /** Eltern und darüber deren Eltern; die Linie endet über der Geschwisterreihe. */
    private void parents(FamilyCircle circle, List<Person> fatherParents, List<Person> motherParents,
                         double top, double siblingBarY) {
        double width = CARD_WIDTH;
        if (circle.father() != null && circle.mother() != null) {
            // Großelternpaare dürfen sich nicht überlappen
            double distance = Math.max(width + PARENT_GAP,
                    rowWidth(fatherParents.size(), CARD_WIDTH, CHILD_GAP) / 2
                            + rowWidth(motherParents.size(), CARD_WIDTH, CHILD_GAP) / 2 + GROUP_GAP);
            double fatherX = -distance / 2;
            double motherX = distance / 2;
            card(circle.father(), "Vater", fatherX - width / 2, top, true);
            card(circle.mother(), "Mutter", motherX - width / 2, top, true);
            grandparents(fatherParents, fatherX, top);
            grandparents(motherParents, motherX, top);
            double lineY = top + CARD_HEIGHT / 2;
            line(fatherX + width / 2, lineY, motherX - width / 2, lineY);
            line(0, lineY, 0, siblingBarY);
        } else {
            Person parent = circle.father() != null ? circle.father() : circle.mother();
            card(parent, circle.father() != null ? "Vater" : "Mutter", -width / 2, top, true);
            grandparents(circle.father() != null ? fatherParents : motherParents, 0, top);
            line(0, top + CARD_HEIGHT, 0, siblingBarY);
        }
    }

    /** Großeltern mittig über dem Elternteil bei {@code parentX}. */
    private void grandparents(List<Person> grandparents, double parentX, double parentTop) {
        if (grandparents.isEmpty()) {
            return;
        }
        double width = CARD_WIDTH;
        double x = parentX - rowWidth(grandparents.size(), width, CHILD_GAP) / 2;
        for (Person grandparent : grandparents) {
            card(grandparent, grandparentRole(grandparent), x, 0, false);
            x += width + CHILD_GAP;
        }
        if (grandparents.size() == 2) {
            double lineY = CARD_HEIGHT / 2;
            line(parentX - CHILD_GAP / 2, lineY, parentX + CHILD_GAP / 2, lineY);
            line(parentX, lineY, parentX, parentTop);
        } else {
            line(parentX, CARD_HEIGHT, parentX, parentTop);
        }
    }

    /** Ansatzpunkt der Linie zu einer Gruppe von Kindern. */
    private record Anchor(double x, double y, List<Person> children) {
    }

    /**
     * Partner neben der Person: der erste rechts, der zweite links, weitere abwechselnd
     * weiter außen. Die Kinder hängen an der Linie zwischen Person und Partner, Kinder ohne
     * bekannten Partner direkt unter der Person.
     *
     * @return linker und rechter Rand der Reihe (für die Geschwister)
     */
    private double[] partners(FamilyCircle circle, double top, List<Anchor> anchors) {
        double left = -CARD_WIDTH / 2;
        double right = CARD_WIDTH / 2;
        double width = CARD_WIDTH;
        int index = 0;
        for (FamilyCircle.Partnership partnership : circle.partnerships()) {
            Person partner = partnership.partner();
            if (partner == null) {
                if (!partnership.children().isEmpty()) {
                    anchors.add(new Anchor(0, top + CARD_HEIGHT, partnership.children()));
                }
                continue;
            }
            boolean onRight = index % 2 == 0;
            // weiter außen liegende Partner: Linie etwas tiefer, damit sie unterscheidbar bleibt
            double lineY = top + CARD_HEIGHT / 2 + (index / 2) * 14;
            String role = partnerRole(partner, partnership.married(), partnership.divorced());
            double anchorX;
            if (onRight) {
                double x = right + PARTNER_GAP;
                card(partner, role, x, top, false);
                line(CARD_WIDTH / 2, lineY, x, lineY);
                anchorX = x - PARTNER_GAP / 2;
                right = x + width;
            } else {
                double x = left - PARTNER_GAP - width;
                card(partner, role, x, top, false);
                line(x + width, lineY, -CARD_WIDTH / 2, lineY);
                anchorX = x + width + PARTNER_GAP / 2;
                left = x;
            }
            if (!partnership.children().isEmpty()) {
                anchors.add(new Anchor(anchorX, lineY, partnership.children()));
            }
            index++;
        }
        return new double[] {left, right};
    }

    /** Nächstälteres Geschwister links, nächstjüngeres rechts, an einer Linie unter den Eltern. */
    private void siblings(FamilyCircle circle, double left, double right, double top) {
        double width = CARD_WIDTH;
        double barY = top - ROW_GAP / 2;
        double barLeft = 0;
        double barRight = 0;
        if (circle.olderSibling() != null) {
            double x = left - SIBLING_GAP - width;
            card(circle.olderSibling(), siblingRole(circle.olderSibling(), true), x, top, false);
            barLeft = x + width / 2;
            line(barLeft, barY, barLeft, top);
            if (circle.moreOlder() > 0) {
                more(barLeft, barY, -1, circle.moreOlder(), true, x, top);
            }
        }
        if (circle.youngerSibling() != null) {
            double x = right + SIBLING_GAP;
            card(circle.youngerSibling(), siblingRole(circle.youngerSibling(), false), x, top, false);
            barRight = x + width / 2;
            line(barRight, barY, barRight, top);
            if (circle.moreYounger() > 0) {
                more(barRight, barY, 1, circle.moreYounger(), false, x, top);
            }
        }
        line(barLeft, barY, barRight, barY);
        line(0, barY, 0, top);
    }

    /**
     * Kinder je Partnerschaft, möglichst unter ihrem Ansatzpunkt, ohne Überlappung von links
     * nach rechts gelegt; unter jedem Kind dessen Kinder.
     */
    private void children(List<Anchor> anchors, double rowBottom) {
        if (anchors.isEmpty()) {
            return;
        }
        double top = rowBottom + ROW_GAP;
        double width = CARD_WIDTH;
        List<Anchor> sorted = anchors.stream().sorted(Comparator.comparingDouble(Anchor::x)).toList();
        double previousEnd = Double.NEGATIVE_INFINITY;
        for (int group = 0; group < sorted.size(); group++) {
            Anchor anchor = sorted.get(group);
            List<Double> columns = anchor.children().stream()
                    .map(child -> Math.max(width,
                            rowWidth(FamilyCircle.grandchildren(child).size(), CARD_WIDTH, CHILD_GAP)))
                    .toList();
            double groupWidth = columns.stream().mapToDouble(Double::doubleValue).sum()
                    + (columns.size() - 1) * CHILD_GAP;
            double x = Math.max(anchor.x() - groupWidth / 2, previousEnd + GROUP_GAP);
            previousEnd = x + groupWidth;

            // Querlinien verschiedener Gruppen leicht versetzt, damit sie sich nicht berühren
            double barY = rowBottom + ROW_GAP / 2 - 8 + Math.min(group, 3) * 6;
            double first = Double.NaN;
            double last = Double.NaN;
            for (int i = 0; i < columns.size(); i++) {
                Person child = anchor.children().get(i);
                double childCenter = x + columns.get(i) / 2;
                card(child, childRole(child), childCenter - width / 2, top, true);
                line(childCenter, barY, childCenter, top);
                grandchildren(child, childCenter, top + CARD_HEIGHT);
                first = Double.isNaN(first) ? childCenter : first;
                last = childCenter;
                x += columns.get(i) + CHILD_GAP;
            }
            line(anchor.x(), anchor.y(), anchor.x(), barY);
            line(Math.min(anchor.x(), first), barY, Math.max(anchor.x(), last), barY);
        }
    }

    /** Enkel unter dem Kind mit der Mitte {@code childX}. */
    private void grandchildren(Person child, double childX, double childBottom) {
        List<Person> grandchildren = FamilyCircle.grandchildren(child);
        if (grandchildren.isEmpty()) {
            return;
        }
        double width = CARD_WIDTH;
        double top = childBottom + ROW_GAP;
        double barY = childBottom + ROW_GAP / 2;
        double rowWidth = rowWidth(grandchildren.size(), width, CHILD_GAP);
        double x = childX - rowWidth / 2;
        line(childX, childBottom, childX, barY);
        line(x + width / 2, barY, x + rowWidth - width / 2, barY);
        for (Person grandchild : grandchildren) {
            card(grandchild, grandchildRole(grandchild), x, top, false);
            line(x + width / 2, barY, x + width / 2, top);
            x += width + CHILD_GAP;
        }
    }

    private static double rowWidth(int count, double width, double gap) {
        return count == 0 ? 0 : count * width + (count - 1) * gap;
    }

    /**
     * Hinweis auf weitere, nicht gezeigte Geschwister: eine gestrichelte Verlängerung der
     * Geschwisterlinie nach außen und ein Text unter der Karte.
     *
     * @param direction -1 nach links, 1 nach rechts
     */
    private void more(double fromX, double barY, int direction, int count, boolean older, double cardX, double cardTop) {
        double toX = fromX + direction * (CARD_WIDTH / 2 + MORE_STUB);
        Styles.style(line(fromX, barY, toX, barY), "more");
        Label label = Styles.label("+ " + count + " " + (older ? "ältere" : "jüngere"), Styles.SECONDARY);
        label.setTooltip(new Tooltip(Styles.count(count,
                older ? "weiteres älteres Geschwister" : "weiteres jüngeres Geschwister",
                older ? "weitere ältere Geschwister" : "weitere jüngere Geschwister")
                + "\nÜber " + (older ? "das ältere" : "das jüngere") + " Geschwister erreichbar"));
        label.setPrefWidth(CARD_WIDTH);
        label.setAlignment(Pos.CENTER);
        label.relocate(cardX, cardTop + CARD_HEIGHT + 4);
        content.getChildren().add(label);
        extend(Math.min(fromX, toX), Math.max(fromX, toX), cardTop + CARD_HEIGHT + 24);
    }

    private Line line(double x1, double y1, double x2, double y2) {
        Line line = Styles.style(new Line(x1, y1, x2, y2), "family-tree-line");
        content.getChildren().add(0, line); // Linien hinter die Karten
        return line;
    }

    private void extend(double left, double right, double bottom) {
        minX = Math.min(minX, left);
        maxX = Math.max(maxX, right);
        maxY = Math.max(maxY, bottom);
    }

    /**
     * Karte einer Person im Querformat: links das Porträt, rechts linksbündig Name,
     * Verwandtschaft (entfällt bei der Person in der Mitte) und Lebensdaten.
     *
     * @param role  z. B. „Vater“, oder {@code null} für die Person in der Mitte
     * @param focus gehört zum Bereich, der beim automatischen Zoomen ganz sichtbar sein soll
     *              (Person, Eltern, Kinder)
     */
    private Node card(Person person, String role, double x, double y, boolean focus) {
        boolean isCenter = role == null;
        double padding = 6;
        HBox card = new HBox(8);
        card.setAlignment(Pos.CENTER_LEFT);
        card.setPadding(new Insets(padding));
        Styles.style(card, "family-tree-card");
        if (isCenter) {
            Styles.style(card, "center");
        }
        if (person.isDeceased()) {
            Styles.style(card, "deceased");
        }
        Node portrait = images.plainPortrait(person, PORTRAIT_HEIGHT);

        Label name = Styles.style(new Label(person.getFullName()), "family-tree-name");
        name.setWrapText(true);
        name.setTextAlignment(TextAlignment.LEFT);
        VBox text = new VBox(2, name);
        text.setAlignment(Pos.CENTER_LEFT);
        text.setMinWidth(0);
        HBox.setHgrow(text, Priority.ALWAYS);
        if (!isCenter) {
            text.getChildren().add(Styles.label(role, "family-tree-role"));
        }
        String span = PersonFormat.lifespan(person);
        if (!span.isEmpty()) {
            text.getChildren().add(Styles.label(span, Styles.SECONDARY));
        }
        card.getChildren().addAll(portrait, text);

        card.setMinSize(CARD_WIDTH, CARD_HEIGHT);
        card.setPrefSize(CARD_WIDTH, CARD_HEIGHT);
        card.setMaxSize(CARD_WIDTH, CARD_HEIGHT);
        card.relocate(x, y);
        extend(x, x + CARD_WIDTH, y + CARD_HEIGHT);
        if (focus) {
            focusMinX = Math.min(focusMinX, x);
            focusMaxX = Math.max(focusMaxX, x + CARD_WIDTH);
            focusMinY = Math.min(focusMinY, y);
            focusMaxY = Math.max(focusMaxY, y + CARD_HEIGHT);
        }

        if (!embedded) {
            MenuItem show = new MenuItem("Im Personenfenster zeigen");
            show.setOnAction(e -> jumpTo.accept(person));
            ContextMenu menu = new ContextMenu(show);
            card.setOnContextMenuRequested(e -> menu.show(card, e.getScreenX(), e.getScreenY()));
        }
        if (isCenter) {
            Tooltip.install(card, new Tooltip(PersonFormat.nameWithLifespan(person)));
        } else {
            Tooltip.install(card, new Tooltip(PersonFormat.nameWithLifespan(person)
                    + "\nKlicken, um diese Person in die Mitte zu stellen"));
            card.setOnMouseClicked(e -> {
                if (e.getButton() == MouseButton.PRIMARY && e.isStillSincePress()) {
                    navigate(person);
                }
            });
        }
        content.getChildren().add(card);
        return card;
    }

    // --- Rollen ----------------------------------------------------------------

    private static String siblingRole(Person sibling, boolean older) {
        String prefix = older ? "Älter" : "Jünger";
        return switch (sibling.getSex()) {
            case MALE -> prefix + "er Bruder";
            case FEMALE -> prefix + "e Schwester";
            case UNKNOWN -> prefix + "es Geschwister";
        };
    }

    private static String partnerRole(Person partner, boolean married, boolean divorced) {
        if (divorced) {
            return switch (partner.getSex()) {
                case MALE -> married ? "Ex-Ehemann" : "Ex-Partner";
                case FEMALE -> married ? "Ex-Ehefrau" : "Ex-Partnerin";
                case UNKNOWN -> married ? "Ex-Ehepartner" : "Ex-Partner";
            };
        }
        return switch (partner.getSex()) {
            case MALE -> married ? "Ehemann" : "Partner";
            case FEMALE -> married ? "Ehefrau" : "Partnerin";
            case UNKNOWN -> married ? "Ehepartner" : "Partner";
        };
    }

    private static String childRole(Person child) {
        return switch (child.getSex()) {
            case MALE -> "Sohn";
            case FEMALE -> "Tochter";
            case UNKNOWN -> "Kind";
        };
    }

    private static String grandparentRole(Person grandparent) {
        return switch (grandparent.getSex()) {
            case MALE -> "Großvater";
            case FEMALE -> "Großmutter";
            case UNKNOWN -> "Großelternteil";
        };
    }

    private static String grandchildRole(Person grandchild) {
        return switch (grandchild.getSex()) {
            case MALE -> "Enkel";
            case FEMALE -> "Enkelin";
            case UNKNOWN -> "Enkelkind";
        };
    }
}
