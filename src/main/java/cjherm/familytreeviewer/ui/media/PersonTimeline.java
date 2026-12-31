package cjherm.familytreeviewer.ui.media;

import cjherm.familytreeviewer.ui.common.Styles;
import javafx.geometry.Point2D;
import javafx.scene.Cursor;
import javafx.scene.Node;
import javafx.scene.control.ContextMenu;
import javafx.scene.control.Label;
import javafx.scene.control.Slider;
import javafx.scene.control.Tooltip;
import javafx.scene.input.MouseButton;
import javafx.scene.layout.Pane;
import javafx.scene.layout.Region;
import javafx.scene.shape.Line;
import javafx.scene.shape.Polygon;

import java.util.ArrayList;
import java.util.List;
import java.util.function.Consumer;
import java.util.function.Function;

/**
 * Who appears when in a recording or film (user's wish 2026-12-31): below the time slider, the first names with an
 * arrow to their moment on the slider. Names that would overlap go into further rows. A click reports the moment,
 * a right-click opens its menu.
 */
final class PersonTimeline extends Pane {

    /**
     * A person at a moment.
     *
     * @param name    what is written on it
     * @param tooltip full name and time
     * @param time    in milliseconds
     */
    record Mark(String personId, String name, String tooltip, long time) {
    }

    private static final double ARROW = 7;
    private static final double GAP = 4;
    private static final double ROW_GAP = 3;

    private final Slider slider;
    private final Consumer<Mark> onClick;
    private final Function<Mark, ContextMenu> menu;
    private List<Mark> marks = List.of();
    private double total;

    /** @param slider the time slider the arrows point to */
    PersonTimeline(Slider slider, Consumer<Mark> onClick, Function<Mark, ContextMenu> menu) {
        this.slider = slider;
        this.onClick = onClick;
        this.menu = menu;
        setMinHeight(0);
    }

    /**
     * @param newMarks sorted by time
     * @param millis   length of the medium
     */
    void show(List<Mark> newMarks, double millis) {
        marks = newMarks;
        total = millis;
        rebuild();
    }

    /** Puts everything at its place; call again when the slider's size has changed. */
    void rebuild() {
        getChildren().clear();
        if (marks.isEmpty() || total <= 0 || getScene() == null || slider.getWidth() <= 0) {
            setPrefHeight(0);
            return;
        }
        List<Label> labels = new ArrayList<>();
        for (Mark mark : marks) {
            labels.add(label(mark));
        }
        getChildren().addAll(labels);
        applyCss();
        double[] left = new double[marks.size()];
        double[] width = new double[marks.size()];
        for (int i = 0; i < left.length; i++) {
            width[i] = Math.ceil(labels.get(i).prefWidth(Region.USE_COMPUTED_SIZE));
            left[i] = Math.max(GAP, Math.min(getWidth() - width[i] - GAP, position(marks.get(i)) - width[i] / 2));
        }
        int[] rows = rows(left, width);
        double rowHeight = Math.ceil(labels.get(0).prefHeight(Region.USE_COMPUTED_SIZE));
        List<Node> arrows = new ArrayList<>();
        int last = 0;
        for (int i = 0; i < rows.length; i++) {
            double x = position(marks.get(i));
            double y = ARROW + rows[i] * (rowHeight + ROW_GAP);
            Line line = new Line(x, ARROW - 1, x, y + 1);
            Polygon head = new Polygon(x, 0, x + ARROW * 0.7, ARROW, x - ARROW * 0.7, ARROW);
            arrows.add(Styles.style(line, "timeline-line"));
            arrows.add(Styles.style(head, "timeline-arrow"));
            labels.get(i).resizeRelocate(left[i], y, width[i], rowHeight);
            labels.get(i).setPrefWidth(width[i]);
            last = Math.max(last, rows[i]);
        }
        getChildren().addAll(0, arrows); // behind the names
        setPrefHeight(ARROW + (last + 1) * (rowHeight + ROW_GAP) + 4);
    }

    /** The row of each name: the first one in which it does not touch the name before it. */
    static int[] rows(double[] left, double[] width) {
        int[] rows = new int[left.length];
        List<Double> ends = new ArrayList<>();
        for (int i = 0; i < left.length; i++) {
            int row = 0;
            while (row < ends.size() && ends.get(row) + GAP > left[i]) {
                row++;
            }
            double end = left[i] + width[i];
            if (row == ends.size()) {
                ends.add(end);
            } else {
                ends.set(row, end);
            }
            rows[i] = row;
        }
        return rows;
    }

    /** Where the middle of the slider's thumb is at the moment. */
    private double position(Mark mark) {
        Node thumb = slider.lookup(".thumb");
        double thumbWidth = thumb == null ? 0 : thumb.getLayoutBounds().getWidth();
        double x = thumbWidth / 2 + (slider.getWidth() - thumbWidth) * Math.min(1, mark.time() / total);
        Point2D inScene = slider.localToScene(x, 0);
        return sceneToLocal(inScene).getX();
    }

    private Label label(Mark mark) {
        Label label = Styles.label(mark.name(), "timeline-person");
        label.setCursor(Cursor.HAND);
        label.setTooltip(new Tooltip(mark.tooltip()));
        label.setOnMouseClicked(e -> {
            if (e.getButton() == MouseButton.PRIMARY) {
                onClick.accept(mark);
            }
        });
        label.setOnContextMenuRequested(e -> menu.apply(mark).show(label, e.getScreenX(), e.getScreenY()));
        return label;
    }
}
