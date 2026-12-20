package cjherm.familytreeviewer.ui.main;

import cjherm.familytreeviewer.texts.Texts;

import java.util.Locale;

/**
 * What a book page shows; chosen via the bookmarks on its outer edge, in this order from top to bottom
 * (user's wish).
 */
enum Page {
    PERSON("page.person"), LIST("page.list"), MEDIA("page.media"), TREE("page.tree"), CALENDAR("page.calendar"),
    MAP("page.map");

    final String title;

    Page(String key) {
        this.title = Texts.get(key);
    }

    /** CSS class of its bookmark, e.g. {@code bookmark-tree}. */
    String styleClass() {
        return "bookmark-" + name().toLowerCase(Locale.ROOT);
    }

    /** The page with this stored name ({@link #name()}, never renamed), or {@code null}. */
    static Page parse(String name) {
        for (Page page : values()) {
            if (page.name().equals(name)) {
                return page;
            }
        }
        return null;
    }

    /**
     * The page that replaces the map when the map is switched off: the person, or the family tree if the other
     * page already shows the person.
     */
    static Page insteadOfMap(Page otherSide) {
        return otherSide == PERSON ? TREE : PERSON;
    }
}
