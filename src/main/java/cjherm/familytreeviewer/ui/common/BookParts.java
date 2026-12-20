package cjherm.familytreeviewer.ui.common;

import javafx.geometry.Pos;
import javafx.scene.Group;
import javafx.scene.Node;
import javafx.scene.control.Label;
import javafx.scene.layout.HBox;
import javafx.scene.layout.Priority;
import javafx.scene.layout.Region;
import javafx.scene.layout.StackPane;
import javafx.scene.shape.Ellipse;
import javafx.scene.shape.SVGPath;

/**
 * Building blocks of the book look of the main window: page titles, the ornamental line below a page's header
 * and the oval medallion around portraits. Their look is in {@code app.css}.
 */
public final class BookParts {

    /** "+" symbol (24 × 24 view box), e.g. for the add buttons. */
    public static final String PLUS = "M19 13h-6v6h-2v-6H5v-2h6V5h2v6h6v2z";
    /** Small diamond in the middle of the ornamental line, 10 × 10. */
    private static final String DIAMOND = "M0 5 L5 0 L10 5 L5 10 Z";
    /** Space between the long lines and the diamond with its short strokes. */
    private static final double ORNAMENT_GAP = 14;
    private static final double ORNAMENT_STUB = 10;
    /** Distance of the inner line of a large medallion from the outer one (double frame). */
    private static final double DOUBLE_RING = 3;
    /** How far the light halo of a large medallion reaches beyond its frame. */
    private static final double HALO = 5.5;

    private BookParts() {
    }

    /** Title of a page, e.g. "Family tree". */
    public static Label pageTitle(String text) {
        return Styles.label(text, "page-title");
    }

    /**
     * Symbol for a button from an SVG path in a 24 × 24 view box, shown at 3/4 size; coloured by the stylesheet
     * (class {@code edit-icon}).
     */
    public static Node icon(String path) {
        SVGPath shape = Styles.style(new SVGPath(), "edit-icon");
        shape.setContent(path);
        shape.setScaleX(0.75);
        shape.setScaleY(0.75);
        return new Group(shape);
    }

    /** Line across the page with a small diamond in the middle, below the header of a page. */
    public static Node ornament() {
        Region left = Styles.style(new Region(), "ornament-line");
        Region right = Styles.style(new Region(), "ornament-line");
        HBox.setHgrow(left, Priority.ALWAYS);
        HBox.setHgrow(right, Priority.ALWAYS);
        SVGPath diamond = Styles.style(new SVGPath(), "ornament-diamond");
        diamond.setContent(DIAMOND);
        HBox line = new HBox(left, gap(), stub(), diamond, stub(), gap(), right);
        line.setAlignment(Pos.CENTER);
        line.setMouseTransparent(true);
        return Styles.style(line, "ornament");
    }

    private static Region gap() {
        Region gap = new Region();
        gap.setMinWidth(ORNAMENT_GAP);
        return gap;
    }

    private static Region stub() {
        Region stub = Styles.style(new Region(), "ornament-line");
        stub.setMinWidth(ORNAMENT_STUB);
        stub.setPrefWidth(ORNAMENT_STUB);
        return stub;
    }

    /**
     * Oval frame around a portrait: cuts the portrait to an ellipse and draws a brass ring around it. A large
     * medallion (person page) gets a double ring and a light halo.
     *
     * @param portrait a portrait of exactly {@code width} × {@code height}; it keeps its clicks and menus
     */
    public static StackPane medallion(Node portrait, double width, double height, boolean large) {
        double rx = width / 2;
        double ry = height / 2;
        portrait.setClip(new Ellipse(rx, ry, rx, ry));
        StackPane box = new StackPane(portrait, ring(rx, ry, "medallion-ring"));
        Styles.style(box, "medallion");
        if (large) {
            Styles.style(box, "large");
            box.getChildren().add(0, ring(rx + HALO, ry + HALO, "medallion-halo"));
            box.getChildren().add(ring(rx - DOUBLE_RING, ry - DOUBLE_RING, "medallion-ring"));
        }
        return box;
    }

    private static Ellipse ring(double rx, double ry, String styleClass) {
        Ellipse ring = Styles.style(new Ellipse(rx, ry), styleClass);
        ring.setMouseTransparent(true);
        return ring;
    }
}
