package de.familytreeviewer.ui;

import javafx.scene.Node;
import javafx.scene.layout.Region;
import javafx.scene.layout.StackPane;

/**
 * Zwei Seiten im Hochformat DIN A4 (Breite : Höhe = 1 : √2) nebeneinander, mittig im
 * verfügbaren Platz. Die Seiten wachsen mit dem Fenster, werden aber nie kleiner als
 * {@link #MIN_PAGE_WIDTH}, damit nichts gequetscht wird. Rechts an der rechten Seite stehen
 * Lesezeichen (wie bei einem Buch), die bestimmen, was die rechte Seite zeigt.
 */
final class PagesPane extends Region {

    /** Höhe : Breite einer A4-Seite. */
    private static final double A4 = Math.sqrt(2);
    static final double MIN_PAGE_WIDTH = 420;
    private static final double GAP = 16;
    private static final double PADDING = 16;
    /** Platz für die Lesezeichen rechts neben der rechten Seite. */
    static final double BOOKMARKS_WIDTH = 34;
    /** Abstand der Lesezeichen von der Oberkante der Seite. */
    private static final double BOOKMARKS_TOP = 40;

    private final Region left;
    private final Region right;
    private final Node bookmarks;

    /** @param bookmarks Lesezeichen, die an der rechten Kante der rechten Seite hängen */
    PagesPane(Node leftContent, Node rightContent, Node bookmarks) {
        left = page(leftContent);
        right = page(rightContent);
        this.bookmarks = bookmarks;
        // Lesezeichen hinter der Seite, damit die Seite die Klebekante überdeckt
        getChildren().addAll(bookmarks, left, right);
        Styles.style(this, "pages");
    }

    private static Region page(Node content) {
        StackPane page = new StackPane(content);
        Styles.style(page, "page");
        return page;
    }

    /** Größe einer Seite bei der angegebenen Fläche (nie kleiner als die Mindestgröße). */
    static double pageWidth(double width, double height) {
        double fit = Math.min((width - 2 * PADDING - GAP - BOOKMARKS_WIDTH) / 2, (height - 2 * PADDING) / A4);
        return Math.max(MIN_PAGE_WIDTH, fit);
    }

    /** Fläche, die zwei Seiten der angegebenen Höhe brauchen: {Breite, Höhe}. */
    static double[] sizeForPageHeight(double pageHeight) {
        double pageWidth = Math.max(MIN_PAGE_WIDTH, pageHeight / A4);
        return new double[] {2 * pageWidth + GAP + BOOKMARKS_WIDTH + 2 * PADDING, pageWidth * A4 + 2 * PADDING};
    }

    @Override
    protected void layoutChildren() {
        double pageWidth = pageWidth(getWidth(), getHeight());
        double pageHeight = pageWidth * A4;
        double x = Math.max(PADDING, (getWidth() - 2 * pageWidth - GAP - BOOKMARKS_WIDTH) / 2);
        double y = Math.max(PADDING, (getHeight() - pageHeight) / 2);
        left.resizeRelocate(snapPositionX(x), snapPositionY(y), snapSizeX(pageWidth), snapSizeY(pageHeight));
        right.resizeRelocate(snapPositionX(x + pageWidth + GAP), snapPositionY(y),
                snapSizeX(pageWidth), snapSizeY(pageHeight));
        bookmarks.autosize();
        // 1 px unter die Seite geschoben: die Lesezeichen sehen angeklebt aus
        bookmarks.relocate(snapPositionX(x + 2 * pageWidth + GAP - 1), snapPositionY(y + BOOKMARKS_TOP));
    }

    @Override
    protected double computeMinWidth(double height) {
        return 2 * MIN_PAGE_WIDTH + GAP + BOOKMARKS_WIDTH + 2 * PADDING;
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
