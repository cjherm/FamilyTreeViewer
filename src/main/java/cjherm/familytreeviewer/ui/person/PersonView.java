package cjherm.familytreeviewer.ui.person;

import cjherm.familytreeviewer.app.AppSettings;
import cjherm.familytreeviewer.map.OsmLink;
import cjherm.familytreeviewer.model.Activity;
import cjherm.familytreeviewer.model.Age;
import cjherm.familytreeviewer.model.Event;
import cjherm.familytreeviewer.model.Family;
import cjherm.familytreeviewer.model.MediaItem;
import cjherm.familytreeviewer.model.Person;
import cjherm.familytreeviewer.model.Sex;
import cjherm.familytreeviewer.texts.Texts;
import cjherm.familytreeviewer.ui.common.Browser;
import cjherm.familytreeviewer.ui.common.Styles;
import cjherm.familytreeviewer.ui.format.GedcomDateFormatter;
import cjherm.familytreeviewer.ui.format.PersonFormat;
import cjherm.familytreeviewer.ui.media.MediaSection;
import javafx.geometry.Insets;
import javafx.geometry.Pos;
import javafx.geometry.VPos;
import javafx.scene.Group;
import javafx.scene.Node;
import javafx.scene.control.Button;
import javafx.scene.control.ContextMenu;
import javafx.scene.control.MenuItem;
import javafx.scene.control.Hyperlink;
import javafx.scene.control.Label;
import javafx.scene.control.ScrollPane;
import javafx.scene.control.Separator;
import javafx.scene.control.Tooltip;
import javafx.scene.shape.SVGPath;
import javafx.scene.image.Image;
import javafx.scene.input.Clipboard;
import javafx.scene.input.ClipboardContent;
import javafx.scene.layout.BorderPane;
import javafx.scene.layout.ColumnConstraints;
import javafx.scene.layout.GridPane;
import javafx.scene.layout.HBox;
import javafx.scene.layout.Priority;
import javafx.scene.layout.Region;
import javafx.scene.layout.StackPane;
import javafx.scene.layout.VBox;

import java.time.LocalDate;
import java.util.ArrayList;
import java.util.List;
import java.util.Optional;
import java.util.function.BiConsumer;
import java.util.function.Consumer;

/**
 * Shows the data of a person and their immediate family.
 * <p>
 * The buttons on the left and right jump to the next older or next younger sibling
 * (parents and children are reached via the family tree or the links in the text).
 * The pencil button at the top right opens the edit dialog.
 * Relatives in the text are also shown as links.
 */
public class PersonView extends BorderPane {

    /** Access to the images of the chronicle for the media section. */
    public interface MediaSupport {
        /** All images on which the person is tagged or with which they are linked. */
        List<MediaItem> mediaOf(Person person);

        /** Thumbnail at the given height. */
        Image thumbnail(MediaItem image, double height);

        /** Opens the images for viewing and tagging, starting at {@code index}. */
        void open(List<MediaItem> images, int index);

        /** Portrait of the person (or a placeholder) at the given height, with click and context menu actions. */
        Node portrait(Person person, double height);

        /** Sets a crop of the image as the person's portrait (with the crop dialog). */
        void usePortrait(Person person, MediaItem image);
    }

    private static final double NAV_BUTTON_WIDTH = 110;
    /** Width of the side bars; kept even when the button is hidden. */
    private static final double SIDE_BAR_WIDTH = 40;

    private final Consumer<Person> navigator;
    private final VBox content = new VBox(16);

    private final Button editButton = editButton();
    private final Button olderSiblingButton = navButton(Texts.get("personView.siblings"));
    private final Button youngerSiblingButton = navButton(Texts.get("personView.siblings"));

    /** Height of the portrait; width in passport format. */
    private static final double PORTRAIT_HEIGHT = 140;

    private final MediaSupport images;
    private final MediaSection media;
    private Person person;
    /** Shows a place of the person on the in-app map (label such as "Birth", event). */
    private BiConsumer<String, Event> onShowPlace = (what, event) -> openInBrowser(event);

    /**
     * @param navigator called when jumping to a relative
     * @param onEdit    called with the shown person when "Edit" is clicked
     * @param images    portrait on top and images for the media section
     */
    public PersonView(Consumer<Person> navigator, Consumer<Person> onEdit, MediaSupport images) {
        this.navigator = navigator;
        this.images = images;
        this.media = new MediaSection(images);

        content.setPadding(new Insets(24));
        ScrollPane scroll = new ScrollPane(content);
        scroll.setFitToWidth(true);
        Styles.style(scroll, "person-view-scroll"); // without a border, separator lines are enough
        setCenter(scroll);

        editButton.setOnAction(e -> onEdit.accept(person));
        olderSiblingButton.setOnAction(e -> navigateTo(person.getOlderSibling()));
        youngerSiblingButton.setOnAction(e -> navigateTo(person.getYoungerSibling()));

        Region spacer = new Region();
        HBox.setHgrow(spacer, Priority.ALWAYS);
        setTop(navBar(spacer, editButton));
        setLeft(sideBar(olderSiblingButton, -90));
        setRight(sideBar(youngerSiblingButton, 90));

        showEmpty();
    }

    /** Shows the current person again (e.g. after changes to images). */
    public void refresh() {
        show(person);
    }

    public void showEmpty() {
        person = null;
        updateNavButtons();
        content.getChildren().setAll(new Label(Texts.get("personView.noPerson")));
    }

    public void show(Person person) {
        if (person == null) {
            showEmpty();
            return;
        }
        this.person = person;
        updateNavButtons();
        List<Node> items = new ArrayList<>();

        Label name = new Label(PersonFormat.fullName(person));
        name.setStyle("-fx-font-size: 24px; -fx-font-weight: bold;");
        LocalDate today = LocalDate.now();
        Optional<Age> age = Age.of(person, today);
        // one line, e.g. "née Müller, 1923–2008, died at the age of 84" or "* 1976, 50 years old"
        List<String> parts = new ArrayList<>();
        if (person.getBirthSurname() != null) {
            parts.add(Texts.get("person.bornAs", person.getBirthSurname()));
        }
        String span = PersonFormat.lifespan(person);
        if (!span.isEmpty()) {
            parts.add(span);
        }
        if (age.isPresent()) {
            String ageText = PersonFormat.age(age.get(), parts.isEmpty());
            parts.add(age.get().deceased() ? ageText : Texts.get("age.living", ageText));
        }
        VBox title = new VBox(2, name);
        if (!parts.isEmpty()) {
            title.getChildren().add(Styles.label(String.join(", ", parts), Styles.SECONDARY));
        }
        Age.daysUntilBirthday(person, today).ifPresent(days ->
                title.getChildren().add(Styles.label(PersonFormat.birthday(days, person.isDeceased()), Styles.BIRTHDAY)));
        HBox header = new HBox(16, images.portrait(person, PORTRAIT_HEIGHT), title);
        header.setAlignment(Pos.CENTER_LEFT);
        items.add(header);

        // Sections and lines without data are left out (user's wish): no "unknown" or "none recorded".
        // Only an explicit "no siblings"/"no children" flag is shown.
        addSection(items, Texts.get("personView.personalData"), personalData(person));
        if (!person.getEducation().isEmpty()) {
            items.add(section(Texts.get("personView.education"), activities(person.getEducation(), Texts.get("personView.education"))));
        }
        if (!person.getOccupations().isEmpty()) {
            items.add(section(Texts.get("personView.occupation"), activities(person.getOccupations(), Texts.get("personView.occupation"))));
        }
        addSection(items, Texts.get("personView.parents"), parents(person));
        addSection(items, Texts.get("personView.siblings"), siblings(person));
        addSection(items, Texts.get("personView.partnersAndChildren"), partnersAndChildren(person));
        if (!person.getNotes().isEmpty()) {
            items.add(section(Texts.get("personView.notes"), notes(person)));
        }
        addSection(items, Texts.get("page.media"), media.content(person)); // always the last section

        content.getChildren().setAll(items);
    }

    // --- Navigation --------------------------------------------------------

    private void updateNavButtons() {
        editButton.setDisable(person == null);
        showIfPresent(olderSiblingButton, person == null ? null : person.getOlderSibling(), null);
        showIfPresent(youngerSiblingButton, person == null ? null : person.getYoungerSibling(), null);
    }

    /**
     * Hides the button if there is no target; its space stays free.
     *
     * @param text label, or {@code null} for "Brother"/"Sister" depending on the target
     */
    private static void showIfPresent(Button button, Person target, String text) {
        button.setVisible(target != null);
        button.setTooltip(tooltip(target));
        if (target != null) {
            button.setText(text != null ? text : siblingLabel(target));
        }
    }

    private static String siblingLabel(Person sibling) {
        return switch (sibling.getSex()) {
            case MALE -> Texts.get("personView.brother");
            case FEMALE -> Texts.get("personView.sister");
            case UNKNOWN -> Texts.get("personView.siblings");
        };
    }

    private static Tooltip tooltip(Person target) {
        return target == null ? null : new Tooltip(PersonFormat.nameWithLifespan(target));
    }

    private void navigateTo(Person target) {
        if (target != null) {
            navigator.accept(target);
        }
    }

    /** Pencil symbol (Material Icons "edit", Apache License 2.0), 24 × 24. */
    private static final String PENCIL = "M3 17.25V21h3.75L17.81 9.94l-3.75-3.75L3 17.25z"
            + "M20.71 7.04c.39-.39.39-1.02 0-1.41l-2.34-2.34c-.39-.39-1.02-.39-1.41 0l-1.83 1.83 3.75 3.75 1.83-1.83z";

    /** "Edit" button as a pencil symbol; the text is in the tooltip. */
    private static Button editButton() {
        SVGPath pencil = Styles.style(new SVGPath(), "edit-icon");
        pencil.setContent(PENCIL);
        pencil.setScaleX(0.75);
        pencil.setScaleY(0.75);
        Button button = new Button();
        button.setGraphic(new Group(pencil));
        button.setTooltip(new Tooltip(Texts.get("personView.edit")));
        button.setAccessibleText(Texts.get("personView.edit"));
        return button;
    }

    private static Button navButton(String text) {
        Button button = new Button(text);
        button.setMinWidth(NAV_BUTTON_WIDTH);
        return button;
    }

    /** Side bar with a button rotated by {@code angle} degrees, vertically centred. */
    private static StackPane sideBar(Button button, double angle) {
        button.setRotate(angle);
        StackPane bar = new StackPane(new Group(button));
        bar.setMinWidth(SIDE_BAR_WIDTH);
        bar.setPrefWidth(SIDE_BAR_WIDTH);
        bar.setStyle("-fx-background-color: -fx-background;");
        return bar;
    }

    private static HBox navBar(Node... nodes) {
        HBox bar = new HBox(8, nodes);
        bar.setAlignment(Pos.CENTER_LEFT);
        bar.setPadding(new Insets(8, 12, 8, 12));
        bar.setStyle("-fx-background-color: -fx-background;");
        return bar;
    }

    private Node personalData(Person person) {
        GridPane grid = grid();
        int row = 0;
        if (person.getSex() != Sex.UNKNOWN) {
            row = addRow(grid, row, Texts.get("personView.sex"), text(PersonFormat.sex(person.getSex())));
        }
        row = addOptionalEvent(grid, row, Texts.get("event.birth"), person.getBirth());
        row = addOptionalEvent(grid, row, Texts.get("event.baptism"), person.getBaptism());
        row = addOptionalEvent(grid, row, Texts.get("event.firstCommunion"), person.getFirstCommunion());
        row = addOptionalEvent(grid, row, Texts.get("event.confirmation"), person.getConfirmation());
        if (person.isDeceased()) {
            Event death = person.getDeath();
            // deceased without date and place is still information
            row = addRow(grid, row, Texts.get("event.death"), death == null || death.isEmpty()
                    ? text(Texts.get("personView.deceased")) : eventNode(Texts.get("event.death"), death));
        }
        if (AppSettings.isNameDaysEnabled() && person.getNameDay() != null) {
            row = addRow(grid, row, Texts.get("personView.nameDay"), new Label(NameDayField.longText(person.getNameDay())));
        }
        return row == 0 ? null : grid;
    }

    /**
     * Education or occupations: per entry the name on the left, institution or employer plus
     * period and place on the right (place as a map link).
     *
     * @param fallback label for entries without a name
     */
    private Node activities(List<Activity> entries, String fallback) {
        // own column width: types such as "Kindergarten/Kita" are longer than the other labels
        GridPane grid = new GridPane();
        grid.setHgap(16);
        grid.setVgap(8);
        int row = 0;
        for (Activity entry : entries) {
            VBox value = new VBox(2);
            if (entry.agency() != null) {
                value.getChildren().add(text(entry.agency()));
            }
            if (entry.date() != null || entry.place() != null) {
                value.getChildren().add(eventNode(entry.name() == null ? fallback : entry.name(),
                        new Event(entry.date(), entry.place())));
            }
            if (value.getChildren().isEmpty()) {
                // only the name (e.g. "Ingenieur"): as normal text, not as an empty "Ingenieur:" row
                Label name = text(entry.name() == null ? fallback : entry.name());
                grid.add(name, 0, row++, 2, 1);
                continue;
            }
            row = addRow(grid, row, entry.name() == null ? fallback : entry.name(), value);
        }
        return grid;
    }

    private Node parents(Person person) {
        GridPane grid = grid();
        int row = 0;
        for (Family family : person.getParentFamilies()) {
            if (family.getHusband() != null) {
                row = addRow(grid, row, Texts.get("personView.father"), parentEntry(family.getHusband()));
            }
            if (family.getWife() != null) {
                row = addRow(grid, row, Texts.get("personView.mother"), parentEntry(family.getWife()));
            }
        }
        return row == 0 ? null : grid;
    }

    /** Parent; red with a conflict link if they are flagged "Has no children". */
    private Node parentEntry(Person parent) {
        if (!parent.hasNoChildrenFlag()) {
            return personLink(parent);
        }
        return new VBox(2, conflictPersonLink(parent),
                conflictLink(parent, Texts.get("personView.parentSaysNoChildren", PersonFormat.fullName(parent))));
    }

    private Node siblings(Person person) {
        List<Person> siblings = person.getSiblings();
        if (siblings.isEmpty()) {
            return person.hasNoSiblingsFlag() ? known(Texts.get("conflict.flag.siblings")) : null;
        }
        VBox box = new VBox(2);
        siblings.forEach(s -> box.getChildren().add(personLink(s)));
        if (person.hasNoSiblingsFlag()) {
            box.getChildren().add(conflictLabel(Texts.get("conflict.flag.siblings")));
            for (Person parent : person.getNoSiblingsConflicts()) {
                box.getChildren().add(conflictLink(parent,
                        Texts.get("personView.parentSaysMoreChildren", PersonFormat.fullName(parent))));
            }
        }
        return box;
    }

    private Node partnersAndChildren(Person person) {
        if (person.getSpouseFamilies().isEmpty()) {
            return person.hasNoChildrenFlag() ? known(Texts.get("conflict.flag.children")) : null;
        }
        VBox box = new VBox(12);
        List<Person> childConflicts = person.getNoChildrenConflicts();
        if (person.hasNoChildrenFlag()) {
            box.getChildren().add(childConflicts.isEmpty()
                    ? known(Texts.get("conflict.flag.children"))
                    : conflictLabel(Texts.get("conflict.flag.children")));
        }
        for (Family family : person.getSpouseFamilies()) {
            GridPane grid = grid();
            int row = 0;
            Person partner = family.getPartnerOf(person);
            if (partner != null) {
                row = addRow(grid, row, Texts.get("personView.partner"), personLink(partner));
            }
            row = addOptionalEvent(grid, row, Texts.get("event.engagement"), family.getEngagement());
            row = addOptionalEvent(grid, row, Texts.get("event.marriage"), family.getMarriage());
            if (family.isDivorced()) {
                Event divorce = family.getDivorce();
                row = addRow(grid, row, Texts.get("event.divorce"),
                        divorce == null || divorce.isEmpty() ? text(Texts.get("event.divorced")) : eventNode(Texts.get("event.divorce"), divorce));
            }
            VBox children = new VBox(2);
            List<Person> siblingConflicts = family.getNoSiblingsConflicts();
            for (Person child : family.getChildren()) {
                boolean conflict = childConflicts.contains(child) || siblingConflicts.contains(child);
                children.getChildren().add(conflict ? conflictPersonLink(child) : personLink(child));
                if (childConflicts.contains(child)) {
                    children.getChildren().add(conflictLink(child,
                            Texts.get("personView.contradictsNoChildren")));
                }
                if (siblingConflicts.contains(child)) {
                    children.getChildren().add(conflictLink(child,
                            Texts.get("personView.childSaysNoSiblings", PersonFormat.fullName(child))));
                }
            }
            if (children.getChildren().isEmpty() && person.hasNoChildrenFlag()) {
                children.getChildren().add(known(Texts.get("personView.none")));
            }
            if (!children.getChildren().isEmpty()) {
                row = addRow(grid, row, Texts.get("personView.children"), children);
            }
            if (row > 0) {
                box.getChildren().add(grid); // a family without partner, events and children shows nothing
            }
        }
        return box.getChildren().isEmpty() ? null : box;
    }

    private Node notes(Person person) {
        VBox box = new VBox(8);
        for (String note : person.getNotes()) {
            Label label = new Label(note);
            label.setWrapText(true);
            box.getChildren().add(label);
        }
        return box;
    }

    // --- Helper methods -----------------------------------------------------

    private Node personLink(Person person) {
        Hyperlink link = new Hyperlink(PersonFormat.nameWithLifespan(person));
        link.setPadding(Insets.EMPTY);
        link.setOnAction(e -> navigator.accept(person));
        return link;
    }

    // --- Conflicts and "known: none" -------------------------------------

    /** Confirmed "none" flag. */
    private static Label known(String text) {
        return new Label(text);
    }

    private static Label conflictLabel(String text) {
        return Styles.label(text, Styles.CONFLICT);
    }

    /** Person as a red link (the entry is part of a conflict). */
    private Node conflictPersonLink(Person person) {
        Hyperlink link = (Hyperlink) personLink(person);
        Styles.style(link, Styles.CONFLICT);
        return link;
    }

    /** Red link "⚠ Konflikt: …" that jumps to the contradicting entry. */
    private Node conflictLink(Person other, String detail) {
        Hyperlink link = new Hyperlink(Texts.get("personView.conflict", detail));
        link.setPadding(Insets.EMPTY);
        Styles.style(link, Styles.CONFLICT);
        link.setTooltip(new Tooltip(Texts.get("personView.jumpTo", PersonFormat.nameWithLifespan(other))));
        link.setOnAction(e -> navigator.accept(other));
        return link;
    }

    /**
     * Date and place; the place is a link that shows it on the in-app map
     * (right-click: also in the browser).
     *
     * @param what type of event for the map, e.g. "Birth"
     */
    private Node eventNode(String what, Event event) {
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

    /** Click on a place: shows it on the in-app map (instead of the browser). */
    public void setOnShowPlace(BiConsumer<String, Event> handler) {
        onShowPlace = handler;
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

    /** Adds the section unless it has no content ({@code body == null}). */
    private static void addSection(List<Node> items, String title, Node body) {
        if (body != null) {
            items.add(section(title, body));
        }
    }

    private static Node section(String title, Node body) {
        Label heading = new Label(title);
        heading.setStyle("-fx-font-size: 15px; -fx-font-weight: bold;");
        return new VBox(6, new Separator(), heading, body);
    }

    private static GridPane grid() {
        GridPane grid = new GridPane();
        grid.setHgap(16);
        grid.setVgap(6);
        ColumnConstraints labels = new ColumnConstraints(90);
        grid.getColumnConstraints().addAll(labels, new ColumnConstraints());
        return grid;
    }

    /** Row only if the event is recorded (with date or place). */
    private int addOptionalEvent(GridPane grid, int row, String label, Event event) {
        return event == null || event.isEmpty() ? row : addRow(grid, row, label, eventNode(label, event));
    }

    private static int addRow(GridPane grid, int row, String label, Node value) {
        Label key = Styles.label(Texts.get("common.label", label), Styles.SECONDARY);
        grid.addRow(row, key, value);
        GridPane.setValignment(key, VPos.TOP);
        return row + 1;
    }

    private static Label text(String value) {
        Label label = new Label(value);
        label.setWrapText(true);
        return label;
    }

}
