package cjherm.familytreeviewer.ui.main;

import cjherm.familytreeviewer.config.AppSettings;
import cjherm.familytreeviewer.log.Log;
import cjherm.familytreeviewer.model.Event;
import cjherm.familytreeviewer.model.FamilyTree;
import cjherm.familytreeviewer.model.Person;
import cjherm.familytreeviewer.net.Http;
import cjherm.familytreeviewer.texts.Texts;
import cjherm.familytreeviewer.ui.calendar.CalendarFilter;
import cjherm.familytreeviewer.ui.calendar.CalendarView;
import cjherm.familytreeviewer.ui.common.Styles;
import cjherm.familytreeviewer.ui.common.Toast;
import cjherm.familytreeviewer.ui.format.PersonFormat;
import cjherm.familytreeviewer.ui.help.Help;
import cjherm.familytreeviewer.ui.map.MapPane;
import cjherm.familytreeviewer.ui.media.GalleryView;
import cjherm.familytreeviewer.ui.media.MediaActions;
import cjherm.familytreeviewer.ui.person.PersonListPane;
import cjherm.familytreeviewer.ui.person.PersonView;
import cjherm.familytreeviewer.ui.tree.FamilyTreeView;
import javafx.geometry.Insets;
import javafx.scene.Node;
import javafx.scene.control.ToggleButton;
import javafx.scene.control.ToggleGroup;
import javafx.scene.input.MouseEvent;
import javafx.scene.layout.StackPane;
import javafx.scene.layout.VBox;
import javafx.stage.Stage;

import java.util.function.BooleanSupplier;
import java.util.EnumMap;
import java.util.List;
import java.util.Map;
import java.util.function.BiConsumer;

/**
 * The two book pages of the main window and their bookmarks: which content is on which page (each content can
 * only be on one page), the lazy creation of map, calendar, gallery and list page, and whether the map may be
 * shown. Start: left the family tree, right the person.
 */
final class BookPages {

    /** One of the two book pages with its bookmarks. */
    private static final class Side {
        private final StackPane holder = new StackPane();
        private final Map<Page, ToggleButton> bookmarks = new EnumMap<>(Page.class);
        /** Below the page bookmarks: first name of the bookmarked person. */
        private final ToggleButton personBookmark;
        private final boolean left;
        private Page page;

        Side(boolean left, Page page) {
            this.left = left;
            this.page = page;
            this.personBookmark = new BookmarkButton("", left);
        }
    }

    private final Stage stage;
    /** Whether name days are switched on in the Chronicle Preferences. */
    private final BooleanSupplier nameDaysEnabled;
    /** For what this PC remembers about the chronicle (the calendar's person selection). */
    private final String chronicleId;
    private final FamilyTree tree;
    private final MediaActions images;
    private final PersonListPane personList;
    private final PersonView personView;
    private final FamilyTreeView treeView;
    private final Runnable afterChange;

    private final Side leftSide = new Side(true, Page.TREE);
    private final Side rightSide = new Side(false, Page.PERSON);
    // only created when first opened (the map only loads something from the internet then)
    private MapPane mapPane;
    private CalendarView calendarView;
    private GalleryView galleryView;
    /** Person list of the "List" page (own instance besides the one in the person view). */
    private PersonListPane listPage;
    private boolean syncingListPage;
    /** Longest first name on its bookmark, so it stays within the height of the book. */
    private static final int MAX_NAME = 20;
    private Person bookmarkedPerson;
    private BiConsumer<Page, Page> onPagesChanged = (left, right) -> { };

    /**
     * @param personList  the selection of the window: selecting a person there shows it everywhere
     * @param afterChange called after the map stored coordinates found for places
     */
    BookPages(Stage stage, FamilyTree tree, MediaActions images, PersonListPane personList, PersonView personView,
              FamilyTreeView treeView, Runnable afterChange, BooleanSupplier nameDaysEnabled, String chronicleId) {
        this.stage = stage;
        this.nameDaysEnabled = nameDaysEnabled;
        this.chronicleId = chronicleId;
        this.tree = tree;
        this.images = images;
        this.personList = personList;
        this.personView = personView;
        this.treeView = treeView;
        this.afterChange = afterChange;
        leftSide.holder.getChildren().setAll(treeView);
        rightSide.holder.getChildren().setAll(personView);
        createPersonBookmark(leftSide);
        createPersonBookmark(rightSide);
        updatePersonBookmarks();
    }

    private void createPersonBookmark(Side side) {
        ToggleButton button = side.personBookmark;
        Styles.style(button, "bookmark");
        Styles.style(button, "bookmark-ribbon");
        Help.on(button, "ribbon");
        button.setFocusTraversable(false);
        button.setMaxWidth(Double.MAX_VALUE);
        VBox.setMargin(button, new Insets(10, 0, 0, 0)); // set apart from the pages
        button.setOnAction(e -> {
            button.setSelected(false); // it is no page that stays open
            Log.info("ui", "Jump to the bookmarked person");
            if (side.page != Page.PERSON) {
                showPage(side, Page.PERSON);
            }
            personList.select(bookmarkedPerson);
        });
    }

    /**
     * The bookmarks with the person's first name (a click shows them on that page); {@code null} hides them. Call it
     * again after another person was selected.
     */
    void setBookmarkedPerson(Person person) {
        bookmarkedPerson = person;
        if (person != null) {
            String name = PersonFormat.firstName(person);
            String text = name.length() > MAX_NAME ? name.substring(0, MAX_NAME - 1) + "…" : name;
            leftSide.personBookmark.setText(text);
            rightSide.personBookmark.setText(text);
        }
        updatePersonBookmarks();
    }

    /**
     * Only next to a page that is not the person's own page already (user's wish 2026-12-30); the family tree with
     * them in the centre does not count.
     */
    private void updatePersonBookmarks() {
        Person selected = personList.getSelected();
        boolean isSelected = bookmarkedPerson != null && selected != null
                && selected.getId().equals(bookmarkedPerson.getId());
        for (Side side : List.of(leftSide, rightSide)) {
            boolean visible = bookmarkedPerson != null && !(isSelected && side.page == Page.PERSON);
            side.personBookmark.setVisible(visible);
            side.personBookmark.setManaged(visible);
        }
    }

    /** The two pages with their bookmarks. */
    PagesPane create() {
        PagesPane pages = new PagesPane(leftSide.holder, rightSide.holder,
                createBookmarks(leftSide), createBookmarks(rightSide));
        updateMapBookmarks();
        return pages;
    }

    /**
     * Bookmarks like in a book, with vertical text on the outer edge of the page: on the right the
     * text runs top to bottom, on the left bottom to top (see {@link BookmarkButton}).
     */
    private Node createBookmarks(Side side) {
        ToggleGroup group = new ToggleGroup();
        VBox box = new VBox(4);
        Styles.style(box, "bookmarks");
        Help.on(box, "bookmarks");
        for (Page p : Page.values()) {
            ToggleButton button = new BookmarkButton(p.title, side.left);
            button.setToggleGroup(group);
            button.setFocusTraversable(false);
            Styles.style(button, "bookmark");
            Styles.style(button, p.styleClass()); // each page has its own colour
            // the selected bookmark stays selected (no "deselecting" by click)
            button.addEventFilter(MouseEvent.MOUSE_PRESSED, e -> {
                if (button.isSelected()) {
                    e.consume();
                }
            });
            if (p == Page.MAP) {
                // switched off: greyed out (CSS class "unavailable"), a click only explains why
                button.addEventFilter(MouseEvent.MOUSE_PRESSED, e -> {
                    if (!mapAvailable()) {
                        e.consume();
                    }
                });
            }
            button.setOnAction(e -> showPage(side, p));
            side.bookmarks.put(p, button);
            button.setMaxWidth(Double.MAX_VALUE);
            box.getChildren().add(button);
        }
        side.bookmarks.get(side.page).setSelected(true);
        box.getChildren().add(side.personBookmark);
        return box;
    }

    /** Called with the left and right page whenever one of them changes. */
    void setOnPagesChanged(BiConsumer<Page, Page> onPagesChanged) {
        this.onPagesChanged = onPagesChanged;
    }

    /** Opens these pages (e.g. the ones of the last time); the map only while it is available. */
    void showPages(Page left, Page right) {
        if (left == right) {
            return;
        }
        if (left != Page.MAP || mapAvailable()) {
            showPage(leftSide, left);
        }
        if (right != Page.MAP || mapAvailable()) {
            showPage(rightSide, right);
        }
    }

    /** Makes sure the person page is open; it takes the right page, unless the family tree is there. */
    void openPersonPage() {
        if (!isOpen(Page.PERSON)) {
            showPage(rightSide.page == Page.TREE ? leftSide : rightSide, Page.PERSON);
        }
    }

    /** Brings the open pages besides person view and family tree to the newly selected person. */
    void personShown(Person person) {
        if (sideShowing(Page.MAP) != null) {
            mapPane.update(person);
        }
        syncListPage(person);
    }

    /**
     * Shows a place of the selected person on the map; opens the map on the other page if possible, so the
     * person stays visible.
     */
    void showPlace(String what, Event event) {
        if (!mapAvailable()) {
            return;
        }
        if (sideShowing(Page.MAP) == null) {
            showPage(leftSide.page == Page.PERSON ? rightSide : leftSide, Page.MAP);
        }
        mapPane.showPlace(personList.getSelected(), what, event);
    }

    /**
     * Whether the map may be shown (online functions and the map allowed in the settings); if not,
     * a toast says where to switch it on.
     */
    private boolean mapAvailable() {
        if (Http.Feature.MAP_TILES.allowed()) {
            return true;
        }
        Log.info("ui", "Map requested while switched off: message shown");
        Toast.show(stage, AppSettings.isOnlineAllowed() ? Texts.get("map.disabledToast") : Texts.get("online.disabledToast"));
        return false;
    }

    /**
     * Greys out the "Map" bookmarks while the map is switched off; a page showing the map then
     * shows another content.
     */
    void updateMapBookmarks() {
        boolean available = Http.Feature.MAP_TILES.allowed();
        for (Side side : List.of(leftSide, rightSide)) {
            ToggleButton bookmark = side.bookmarks.get(Page.MAP);
            bookmark.getStyleClass().remove("unavailable");
            if (!available) {
                bookmark.getStyleClass().add("unavailable");
            }
        }
        Side showing = sideShowing(Page.MAP);
        if (!available && showing != null) {
            Side other = showing == leftSide ? rightSide : leftSide;
            showPage(showing, Page.insteadOfMap(other.page));
        }
    }

    boolean isOpen(Page page) {
        return sideShowing(page) != null;
    }

    /** What the calendar page shows, or would show if it has not been opened yet. */
    CalendarFilter calendarFilter() {
        return calendarView != null ? calendarView.filter()
                : new CalendarFilter(AppSettings.getCalendarPersons(chronicleId), true, true, true,
                        nameDaysEnabled.getAsBoolean());
    }

    /** The page currently showing {@code page}, or {@code null}. */
    private Side sideShowing(Page page) {
        return leftSide.page == page ? leftSide : rightSide.page == page ? rightSide : null;
    }

    /**
     * Opens a page. If the other page already shows this content, the two pages swap their
     * content (each content can only be on one page).
     */
    private void showPage(Side side, Page newPage) {
        Log.info("ui", "Page " + (side == leftSide ? "left" : "right") + ": " + newPage);
        if (side.page == newPage) {
            side.bookmarks.get(newPage).setSelected(true);
            return;
        }
        Side other = side == leftSide ? rightSide : leftSide;
        Page previous = side.page;
        side.page = newPage;
        if (other.page == newPage) {
            other.page = previous;
            other.holder.getChildren().clear(); // release it first, then put it on the other page
            side.holder.getChildren().setAll(content(newPage));
            other.holder.getChildren().setAll(content(previous));
            other.bookmarks.get(previous).setSelected(true);
        } else {
            side.holder.getChildren().setAll(content(newPage));
        }
        side.bookmarks.get(newPage).setSelected(true);
        updatePersonBookmarks();
        onPagesChanged.accept(leftSide.page, rightSide.page);
    }

    /** Content of a page, brought up to date (created the first time). */
    private Node content(Page page) {
        Person person = personList.getSelected();
        return switch (page) {
            case PERSON -> {
                personView.show(person);
                yield personView;
            }
            case TREE -> {
                treeView.show(person);
                yield treeView;
            }
            case MAP -> {
                if (mapPane == null) {
                    mapPane = new MapPane(tree, images, personList::select, places -> {
                        if (tree.setPlaceCoordinates(places)) {
                            afterChange.run();
                        }
                    });
                }
                mapPane.activate(person);
                yield mapPane;
            }
            case CALENDAR -> {
                if (calendarView == null) {
                    calendarView = new CalendarView(personList::getPersons, images,
                            p -> jumpToPerson(Page.CALENDAR, p), nameDaysEnabled,
                            AppSettings.getCalendarPersons(chronicleId),
                            ids -> AppSettings.setCalendarPersons(chronicleId, ids));
                } else {
                    calendarView.refresh();
                }
                yield calendarView;
            }
            case LIST -> {
                if (listPage == null) {
                    listPage = new PersonListPane(tree);
                    // a selection selects the person (e.g. in the family tree); the list stays open
                    listPage.setOnSelect(p -> {
                        if (!syncingListPage && p != null) {
                            personList.select(p);
                        }
                    });
                } else {
                    listPage.reload();
                }
                syncListPage(person);
                yield listPage;
            }
            case MEDIA -> {
                if (galleryView == null) {
                    galleryView = images.galleryView(p -> jumpToPerson(Page.MEDIA, p));
                } else {
                    galleryView.refresh();
                }
                yield galleryView;
            }
        };
    }

    /** Marks the selected person in the "List" page without reporting the selection again. */
    private void syncListPage(Person person) {
        if (listPage != null && person != null && listPage.getSelected() != person) {
            syncingListPage = true;
            listPage.select(person);
            syncingListPage = false;
        }
    }

    /**
     * Jumps to a person from the calendar or media: if "Person" is not open on any page, it is
     * opened on the page of the calendar or media.
     */
    private void jumpToPerson(Page from, Person person) {
        Side side = sideShowing(from);
        if (sideShowing(Page.PERSON) == null && side != null) {
            showPage(side, Page.PERSON);
        }
        personList.select(person);
    }

    /** Updates the open pages after changes (the others are updated when they are opened). */
    void refresh() {
        for (Side side : List.of(leftSide, rightSide)) {
            switch (side.page) {
                case TREE -> treeView.refresh();
                case MAP -> mapPane.refresh();
                case CALENDAR -> calendarView.refresh();
                case MEDIA -> galleryView.refresh();
                case LIST -> listPage.reload();
                default -> { }
            }
        }
    }
}
