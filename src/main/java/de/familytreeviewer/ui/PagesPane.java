package de.familytreeviewer.ui;

import javafx.scene.Node;
import javafx.scene.layout.Region;
import javafx.scene.layout.StackPane;

/**
 * Zwei Seiten im Hochformat DIN A4 (Breite : Höhe = 1 : √2) nebeneinander, mittig im
 * verfügbaren Platz. Die Seiten wachsen mit dem Fenster, werden aber nie kleiner als
 * {@link #MIN_PAGE_WIDTH}, damit nichts gequetscht wird. An den Außenkanten beider Seiten
 * stehen Lesezeichen (wie bei einem Buch), die bestimmen, was die Seite zeigt.
 */
final class PagesPane extends Region {

    /** Höhe : Breite einer A4-Seite. */
    private static final double A4 = Math.sqrt(2);
    static final double MIN_PAGE_WIDTH = 420;
    private static final double GAP = 16;
    private static final double PADDING = 16;
    /** Platz für die Lesezeichen neben einer Seite (links und rechts). */
    static final double BOOKMARKS_WIDTH = 34;
    /** Abstand der Lesezeichen von der Oberkante der Seite. */
    private static final double BOOKMARKS_TOP = 40;

    private final Region left;
    private final Region right;
    private final Node leftBookmarks;
    private final Node rightBookmarks;

    /**
     * @param leftBookmarks  Lesezeichen an der linken Kante der linken Seite
     * @param rightBookmarks Lesezeichen an der rechten Kante der rechten Seite
     */
    PagesPane(Node leftContent, Node rightContent, Node leftBookmarks, Node rightBookmarks) {
        left = page(leftContent);
        right = page(rightContent);
        this.leftBookmarks = leftBookmarks;
        this.rightBookmarks = rightBookmarks;
        // Lesezeichen hinter den Seiten, damit die Seiten die Klebekante überdecken
        getChildren().addAll(leftBookmarks, rightBookmarks, left, right);
        Styles.style(this, "pages");
    }

    private static Region page(Node content) {
        StackPane page = new StackPane(content);
        Styles.style(page, "page");
        return page;
    }

    /** Größe einer Seite bei der angegebenen Fläche (nie kleiner als die Mindestgröße). */
    static double pageWidth(double width, double height) {
        double fit = Math.min((width - 2 * PADDING - GAP - 2 * BOOKMARKS_WIDTH) / 2, (height - 2 * PADDING) / A4);
        return Math.max(MIN_PAGE_WIDTH, fit);
    }

    /** Fläche, die zwei Seiten der angegebenen Höhe brauchen: {Breite, Höhe}. */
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
        right.resizeRelocate(snapPositionX(x + pageWidth + GAP), snapPositionY(y),
                snapSizeX(pageWidth), snapSizeY(pageHeight));
        // 1 px unter die Seite geschoben: die Lesezeichen sehen angeklebt aus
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
