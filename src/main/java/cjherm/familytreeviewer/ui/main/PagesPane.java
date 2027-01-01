package cjherm.familytreeviewer.ui.main;

import cjherm.familytreeviewer.ui.common.Styles;
import cjherm.familytreeviewer.ui.help.Help;
import javafx.css.PseudoClass;
import javafx.geometry.Point2D;
import javafx.scene.Node;
import javafx.scene.input.MouseButton;
import javafx.scene.input.MouseEvent;
import javafx.scene.layout.Region;
import javafx.scene.layout.StackPane;
import javafx.scene.shape.Polygon;
import javafx.scene.shape.Rectangle;

/**
 * An open book on a wooden desk: two pages in A4 portrait format (width : height = 1 : √2) side by side in a
 * leather cover with a stitched seam, brass corners and a ribbon, centred in the available space. The pages grow
 * with the window but never get smaller than {@link #MIN_PAGE_WIDTH}, so nothing gets squeezed. Bookmarks sit
 * outside the cover on both sides and decide what each page shows.
 * <p>
 * Cover, seam and corners are only decoration: they ignore the mouse. The ribbon is the bookmark (user's wish
 * 2026-12-30): invisible until it is set; near the mouse only its outline shows, dashed if a click removes it.
 */
final class PagesPane extends Region {

    /** Height : width of an A4 page. */
    private static final double A4 = Math.sqrt(2);
    static final double MIN_PAGE_WIDTH = 420;
    /** Space between the window edge and the bookmarks (left/right) or the cover (top/bottom). */
    private static final double DESK_X = 20;
    private static final double DESK_Y = 24;
    /** Space for the bookmarks next to the cover (left and right). */
    private static final double BOOKMARKS_WIDTH = 38;
    /** How far the bookmarks reach under the cover, so they look glued in. */
    private static final double BOOKMARKS_TUCK = 4;
    /** Distance of the bookmarks from the top edge of the cover. */
    private static final double BOOKMARKS_TOP = 50;
    /** Leather around the pages. */
    private static final double COVER = 16;
    /** The seam runs this far outside the pages. */
    private static final double STITCH_OFFSET = 7;
    private static final double CORNER = 30;
    private static final double RIBBON_WIDTH = 22;
    private static final double RIBBON_HEIGHT = 112;
    /** Distance of the ribbon from the right edge of the right page. */
    private static final double RIBBON_RIGHT = 44;
    /** Depth of the notch at the lower end of the ribbon. */
    private static final double RIBBON_NOTCH = 16;
    /** The outline of the ribbon appears when the mouse is at most this far away. */
    private static final double RIBBON_NEAR = 16;
    private static final PseudoClass SET = PseudoClass.getPseudoClass("set");
    private static final PseudoClass NEAR = PseudoClass.getPseudoClass("near");

    private final Region left;
    private final Region right;
    private final Node leftBookmarks;
    private final Node rightBookmarks;
    private final Region cover = decoration(new Region(), "book-cover");
    private final Rectangle stitch = decoration(new Rectangle(), "book-stitch");
    private final Polygon[] corners = {
            corner(0, 0, CORNER, 0, 0, CORNER, false), corner(0, 0, CORNER, 0, CORNER, CORNER, false),
            corner(0, 0, CORNER, CORNER, 0, CORNER, true), corner(CORNER, 0, CORNER, CORNER, 0, CORNER, true)};
    private final Polygon ribbon = Styles.style(new Polygon(0, 0, RIBBON_WIDTH, 0, RIBBON_WIDTH, RIBBON_HEIGHT,
            RIBBON_WIDTH / 2, RIBBON_HEIGHT - RIBBON_NOTCH, 0, RIBBON_HEIGHT), "book-ribbon");
    private boolean ribbonAvailable;
    private boolean ribbonNear;
    /** After a click the result is shown (ribbon or nothing) instead of the outline, until the mouse has left. */
    private boolean ribbonClicked;
    private Runnable onRibbonClicked = () -> { };

    /**
     * @param leftBookmarks  bookmarks left of the book
     * @param rightBookmarks bookmarks right of the book
     */
    PagesPane(Node leftContent, Node rightContent, Node leftBookmarks, Node rightBookmarks) {
        left = page(leftContent, "left");
        right = page(rightContent, "right");
        this.leftBookmarks = leftBookmarks;
        this.rightBookmarks = rightBookmarks;
        // bookmarks behind the cover, so it covers their glued edge
        getChildren().addAll(leftBookmarks, rightBookmarks, cover, stitch, left, right);
        getChildren().addAll(corners);
        ribbon.setManaged(false);
        Help.on(ribbon, "ribbon");
        ribbon.setOnMouseClicked(e -> {
            if (e.getButton() == MouseButton.PRIMARY && ribbonAvailable && !ribbonClicked) {
                ribbonClicked = true;
                onRibbonClicked.run();
                updateRibbon();
            }
        });
        // a filter instead of a larger node around the ribbon, which would catch clicks meant for the page
        addEventFilter(MouseEvent.MOUSE_MOVED, e -> mouseNearRibbon(isNearRibbon(e.getSceneX(), e.getSceneY())));
        addEventHandler(MouseEvent.MOUSE_EXITED, e -> mouseNearRibbon(false));
        getChildren().add(ribbon);
        Styles.style(this, "pages");
        updateRibbon();
    }

    /**
     * @param available whether there is a person to bookmark; otherwise the ribbon does not react
     * @param set       whether the bookmark lies here: the ribbon is visible
     */
    void setRibbon(boolean available, boolean set) {
        ribbonAvailable = available;
        ribbon.pseudoClassStateChanged(SET, set);
        updateRibbon();
    }

    /** Called when the ribbon is clicked: set or remove the bookmark. */
    void setOnRibbonClicked(Runnable onRibbonClicked) {
        this.onRibbonClicked = onRibbonClicked;
    }

    private boolean isNearRibbon(double sceneX, double sceneY) {
        Point2D mouse = ribbon.sceneToLocal(sceneX, sceneY);
        return mouse.getX() >= -RIBBON_NEAR && mouse.getX() <= RIBBON_WIDTH + RIBBON_NEAR
                && mouse.getY() >= -RIBBON_NEAR && mouse.getY() <= RIBBON_HEIGHT + RIBBON_NEAR;
    }

    private void mouseNearRibbon(boolean near) {
        if (near != ribbonNear) {
            ribbonNear = near;
            ribbonClicked = false;
            updateRibbon();
        }
    }

    private void updateRibbon() {
        ribbon.setMouseTransparent(!ribbonAvailable);
        ribbon.pseudoClassStateChanged(NEAR, ribbonAvailable && ribbonNear && !ribbonClicked);
    }

    private static <T extends Node> T decoration(T node, String styleClass) {
        Styles.style(node, styleClass);
        node.setMouseTransparent(true);
        node.setManaged(false);
        return node;
    }

    /** Brass triangle on a corner of the cover; the lower ones are a little darker (less light). */
    private static Polygon corner(double x1, double y1, double x2, double y2, double x3, double y3, boolean low) {
        Polygon corner = decoration(new Polygon(x1, y1, x2, y2, x3, y3), "book-corner");
        if (low) {
            Styles.style(corner, "low");
        }
        return corner;
    }

    private static Region page(Node content, String side) {
        StackPane page = new StackPane(content);
        Styles.style(page, "page");
        Styles.style(page, side);
        return page;
    }

    /** Size of a page for the given area (never smaller than the minimum size). */
    static double pageWidth(double width, double height) {
        double fit = Math.min((width - 2 * DESK_X - 2 * BOOKMARKS_WIDTH - 2 * COVER) / 2,
                (height - 2 * DESK_Y - 2 * COVER) / A4);
        return Math.max(MIN_PAGE_WIDTH, fit);
    }

    /** Area two pages of the given height need: {width, height}. */
    static double[] sizeForPageHeight(double pageHeight) {
        double pageWidth = Math.max(MIN_PAGE_WIDTH, pageHeight / A4);
        return new double[] {2 * pageWidth + 2 * COVER + 2 * BOOKMARKS_WIDTH + 2 * DESK_X,
                pageWidth * A4 + 2 * COVER + 2 * DESK_Y};
    }

    @Override
    protected void layoutChildren() {
        double pageWidth = snapSizeX(pageWidth(getWidth(), getHeight()));
        double pageHeight = snapSizeY(pageWidth * A4);
        double coverWidth = 2 * pageWidth + 2 * COVER;
        double coverHeight = pageHeight + 2 * COVER;
        double coverX = snapPositionX(Math.max(DESK_X + BOOKMARKS_WIDTH, (getWidth() - coverWidth) / 2));
        double coverY = snapPositionY(Math.max(DESK_Y, (getHeight() - coverHeight) / 2));
        double pageX = coverX + COVER;
        double pageY = coverY + COVER;

        cover.resizeRelocate(coverX, coverY, coverWidth, coverHeight);
        stitch.setX(pageX - STITCH_OFFSET);
        stitch.setY(pageY - STITCH_OFFSET);
        stitch.setWidth(2 * pageWidth + 2 * STITCH_OFFSET);
        stitch.setHeight(pageHeight + 2 * STITCH_OFFSET);
        left.resizeRelocate(pageX, pageY, pageWidth, pageHeight);
        right.resizeRelocate(pageX + pageWidth, pageY, pageWidth, pageHeight);

        corners[0].relocate(coverX, coverY);
        corners[1].relocate(coverX + coverWidth - CORNER, coverY);
        corners[2].relocate(coverX, coverY + coverHeight - CORNER);
        corners[3].relocate(coverX + coverWidth - CORNER, coverY + coverHeight - CORNER);
        ribbon.relocate(pageX + 2 * pageWidth - RIBBON_RIGHT - RIBBON_WIDTH, coverY);

        leftBookmarks.autosize();
        leftBookmarks.relocate(snapPositionX(coverX - leftBookmarks.getLayoutBounds().getWidth() + BOOKMARKS_TUCK),
                coverY + BOOKMARKS_TOP);
        rightBookmarks.autosize();
        rightBookmarks.relocate(coverX + coverWidth - BOOKMARKS_TUCK, coverY + BOOKMARKS_TOP);
    }

    @Override
    protected double computeMinWidth(double height) {
        return 2 * MIN_PAGE_WIDTH + 2 * COVER + 2 * BOOKMARKS_WIDTH + 2 * DESK_X;
    }

    @Override
    protected double computeMinHeight(double width) {
        return MIN_PAGE_WIDTH * A4 + 2 * COVER + 2 * DESK_Y;
    }

    @Override
    protected double computePrefWidth(double height) {
        return computeMinWidth(height);
    }

    @Override
    protected double computePrefHeight(double width) {
        return computeMinHeight(width);
    }
}
