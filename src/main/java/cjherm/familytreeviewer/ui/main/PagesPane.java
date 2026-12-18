package cjherm.familytreeviewer.ui.main;

import cjherm.familytreeviewer.ui.common.Styles;
import javafx.scene.Node;
import javafx.scene.layout.Region;
import javafx.scene.layout.StackPane;

/**
 * Two pages in A4 portrait format (width : height = 1 : √2) side by side, centred in the
 * available space. The pages grow with the window but never get smaller than
 * {@link #MIN_PAGE_WIDTH}, so nothing gets squeezed. Bookmarks (as in a book) sit on the
 * outer edges of both pages and decide what each page shows.
 */
final class PagesPane extends Region {

    /** Height : width of an A4 page. */
    private static final double A4 = Math.sqrt(2);
    static final double MIN_PAGE_WIDTH = 420;
    private static final double GAP = 16;
    private static final double PADDING = 16;
    /** Space for the bookmarks next to a page (left and right). */
    static final double BOOKMARKS_WIDTH = 34;
    /** Distance of the bookmarks from the top edge of the page. */
    private static final double BOOKMARKS_TOP = 40;

    private final Region left;
    private final Region right;
    private final Region leftShadow = shadow();
    private final Region rightShadow = shadow();
    private final Node leftBookmarks;
    private final Node rightBookmarks;

    /**
     * @param leftBookmarks  bookmarks on the left edge of the left page
     * @param rightBookmarks bookmarks on the right edge of the right page
     */
    PagesPane(Node leftContent, Node rightContent, Node leftBookmarks, Node rightBookmarks) {
        left = page(leftContent);
        right = page(rightContent);
        this.leftBookmarks = leftBookmarks;
        this.rightBookmarks = rightBookmarks;
        // bookmarks behind the pages, so the pages cover the glued edge
        getChildren().addAll(leftBookmarks, rightBookmarks, leftShadow, rightShadow, left, right);
        Styles.style(this, "pages");
    }

    /**
     * The shadow of a page, on its own node behind the page: a node with a shadow effect also catches the clicks
     * on its shadow, which covered the inner half of the bookmarks.
     */
    private static Region shadow() {
        Region shadow = new Region();
        Styles.style(shadow, "page-shadow");
        shadow.setMouseTransparent(true);
        return shadow;
    }

    private static Region page(Node content) {
        StackPane page = new StackPane(content);
        Styles.style(page, "page");
        return page;
    }

    /** Size of a page for the given area (never smaller than the minimum size). */
    static double pageWidth(double width, double height) {
        double fit = Math.min((width - 2 * PADDING - GAP - 2 * BOOKMARKS_WIDTH) / 2, (height - 2 * PADDING) / A4);
        return Math.max(MIN_PAGE_WIDTH, fit);
    }

    /** Area two pages of the given height need: {width, height}. */
    static double[] sizeForPageHeight(double pageHeight) {
        double pageWidth = Math.max(MIN_PAGE_WIDTH, pageHeight / A4);
        return new double[] {2 * pageWidth + GAP + 2 * BOOKMARKS_WIDTH + 2 * PADDING, pageWidth * A4 + 2 * PADDING};
    }

    @Override
    protected void layoutChildren() {
        double pageWidth = pageWidth(getWidth(), getHeight());
        double pageHeight = pageWidth * A4;
        double x = Math.max(PADDING, (getWidth() - 2 * pageWidth - GAP - 2 * BOOKMARKS_WIDTH) / 2)
                + BOOKMARKS_WIDTH;
        double y = Math.max(PADDING, (getHeight() - pageHeight) / 2);
        left.resizeRelocate(snapPositionX(x), snapPositionY(y), snapSizeX(pageWidth), snapSizeY(pageHeight));
        leftShadow.resizeRelocate(snapPositionX(x), snapPositionY(y), snapSizeX(pageWidth), snapSizeY(pageHeight));
        right.resizeRelocate(snapPositionX(x + pageWidth + GAP), snapPositionY(y),
                snapSizeX(pageWidth), snapSizeY(pageHeight));
        rightShadow.resizeRelocate(snapPositionX(x + pageWidth + GAP), snapPositionY(y),
                snapSizeX(pageWidth), snapSizeY(pageHeight));
        // moved 1 px under the page: the bookmarks look glued on
        rightBookmarks.autosize();
        rightBookmarks.relocate(snapPositionX(x + 2 * pageWidth + GAP - 1), snapPositionY(y + BOOKMARKS_TOP));
        leftBookmarks.autosize();
        leftBookmarks.relocate(snapPositionX(x - leftBookmarks.getLayoutBounds().getWidth() + 1),
                snapPositionY(y + BOOKMARKS_TOP));
    }

    @Override
    protected double computeMinWidth(double height) {
        return 2 * MIN_PAGE_WIDTH + GAP + 2 * BOOKMARKS_WIDTH + 2 * PADDING;
    }

    @Override
    protected double computeMinHeight(double width) {
        return MIN_PAGE_WIDTH * A4 + 2 * PADDING;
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
