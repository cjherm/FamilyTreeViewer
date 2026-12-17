package cjherm.familytreeviewer.ui.person;

import cjherm.familytreeviewer.map.OsmLink;
import cjherm.familytreeviewer.model.Event;
import cjherm.familytreeviewer.model.Person;
import cjherm.familytreeviewer.texts.Texts;
import cjherm.familytreeviewer.ui.common.Browser;
import cjherm.familytreeviewer.ui.common.Styles;
import cjherm.familytreeviewer.ui.format.GedcomDateFormatter;
import cjherm.familytreeviewer.ui.format.PersonFormat;
import javafx.geometry.Insets;
import javafx.geometry.Pos;
import javafx.geometry.VPos;
import javafx.scene.Node;
import javafx.scene.control.ContextMenu;
import javafx.scene.control.Hyperlink;
import javafx.scene.control.Label;
import javafx.scene.control.MenuItem;
import javafx.scene.control.Separator;
import javafx.scene.control.Tooltip;
import javafx.scene.input.Clipboard;
import javafx.scene.input.ClipboardContent;
import javafx.scene.layout.ColumnConstraints;
import javafx.scene.layout.GridPane;
import javafx.scene.layout.HBox;
import javafx.scene.layout.Region;
import javafx.scene.layout.VBox;

import java.util.function.BiConsumer;
import java.util.function.Consumer;

/** The building blocks shared by the sections of the person page: links, places, rows, headings. */
final class PersonViewParts {

    private final Consumer<Person> navigator;
    /** Shows a place of the person on the in-app map (label such as "Birth", event). */
    private BiConsumer<String, Event> onShowPlace = (what, event) -> openInBrowser(event);

    /** @param navigator called when jumping to a relative */
    PersonViewParts(Consumer<Person> navigator) {
        this.navigator = navigator;
    }

    void setOnShowPlace(BiConsumer<String, Event> handler) {
        onShowPlace = handler;
    }

    Hyperlink personLink(Person person) {
        Hyperlink link = new Hyperlink(PersonFormat.nameWithLifespan(person));
        link.setPadding(Insets.EMPTY);
        link.setOnAction(e -> navigator.accept(person));
        return link;
    }

    // --- Conflicts and "known: none" -------------------------------------

    /** Confirmed "none" flag. */
    static Label known(String text) {
        return new Label(text);
    }

    static Label conflictLabel(String text) {
        return Styles.label(text, Styles.CONFLICT);
    }

    /** Person as a red link (the entry is part of a conflict). */
    Node conflictPersonLink(Person person) {
        return Styles.style(personLink(person), Styles.CONFLICT);
    }

    /** Red link "⚠ Conflict: …" that jumps to the contradicting entry. */
    Node conflictLink(Person other, String detail) {
        Hyperlink link = new Hyperlink(Texts.get("personView.conflict", detail));
        link.setPadding(Insets.EMPTY);
        Styles.style(link, Styles.CONFLICT);
        link.setTooltip(new Tooltip(Texts.get("personView.jumpTo", PersonFormat.nameWithLifespan(other))));
        link.setOnAction(e -> navigator.accept(other));
        return link;
    }

    // --- Events and places -------------------------------------------------

    /**
     * Date and place; the place is a link that shows it on the in-app map
     * (right-click: also in the browser).
     *
     * @param what type of event for the map, e.g. "Birth"
     */
    Node eventNode(String what, Event event) {
        if (event == null || event.place() == null || event.place().isBlank()) {
            return text(event(event));
        }
        String date = GedcomDateFormatter.format(event.date());
        Hyperlink place = Styles.style(new Hyperlink(event.place()), "place-link");
        place.setWrapText(true);
        place.setOnAction(e -> {
            onShowPlace.accept(what, event);
            place.setVisited(false);
        });
        String where = event.hasCoordinates()
                ? "\n" + Texts.get("place.coordinates", String.format(Texts.locale(), "%.5f", event.latitude()),
                        String.format(Texts.locale(), "%.5f", event.longitude()))
                : "";
        place.setTooltip(new Tooltip(Texts.get("place.showOnMapTooltip") + where));
        MenuItem show = new MenuItem(Texts.get("place.showOnMap"));
        show.setOnAction(e -> onShowPlace.accept(what, event));
        MenuItem browser = new MenuItem(Texts.get("place.openInBrowser", OsmLink.SERVICE_NAME));
        browser.setOnAction(e -> openInBrowser(event));
        MenuItem copy = new MenuItem(Texts.get("place.copy"));
        copy.setOnAction(e -> {
            ClipboardContent content = new ClipboardContent();
            content.putString(event.place());
            Clipboard.getSystemClipboard().setContent(content);
        });
        place.setContextMenu(new ContextMenu(show, browser, copy));

        Label prefix = new Label(date.isEmpty() ? Texts.get("place.inPrefix") : Texts.get("place.dateInPrefix", date));
        prefix.setMinWidth(Region.USE_PREF_SIZE);
        HBox box = new HBox(4, prefix, place);
        box.setAlignment(Pos.BASELINE_LEFT);
        return box;
    }

    private static void openInBrowser(Event event) {
        Browser.open(OsmLink.url(event));
    }

    private static String event(Event event) {
        if (event == null || event.isEmpty()) {
            return ""; // not shown: rows are only added for recorded events
        }
        String date = GedcomDateFormatter.format(event.date());
        if (event.place() == null) {
            return date;
        }
        return date.isEmpty() ? Texts.get("place.in", event.place()) : Texts.get("place.dateIn", date, event.place());
    }

    // --- Layout ------------------------------------------------------------

    static Node section(String title, Node body) {
        Label heading = new Label(title);
        heading.setStyle("-fx-font-size: 15px; -fx-font-weight: bold;");
        return new VBox(6, new Separator(), heading, body);
    }

    static GridPane grid() {
        GridPane grid = new GridPane();
        grid.setHgap(16);
        grid.setVgap(6);
        ColumnConstraints labels = new ColumnConstraints(90);
        grid.getColumnConstraints().addAll(labels, new ColumnConstraints());
        return grid;
    }

    /** Row with the event; only called for recorded events (see {@link PersonRows}). */
    int addEvent(GridPane grid, int row, String label, Event event) {
        return addRow(grid, row, label, eventNode(label, event));
    }

    static int addRow(GridPane grid, int row, String label, Node value) {
        Label key = Styles.label(Texts.get("common.label", label), Styles.SECONDARY);
        grid.addRow(row, key, value);
        GridPane.setValignment(key, VPos.TOP);
        return row + 1;
    }

    static Label text(String value) {
        Label label = new Label(value);
        label.setWrapText(true);
        return label;
    }
}
