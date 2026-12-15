package de.familytreeviewer.ui;

import de.familytreeviewer.AppSettings;
import de.familytreeviewer.model.Age;
import de.familytreeviewer.model.Activity;
import de.familytreeviewer.model.Event;
import de.familytreeviewer.model.ChronikImage;
import de.familytreeviewer.model.Family;
import de.familytreeviewer.model.Person;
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
import java.util.Locale;
import java.util.ArrayList;
import java.util.List;
import java.util.Optional;
import java.util.function.BiConsumer;
import java.util.function.Consumer;

/**
 * Zeigt die Daten einer Person und ihre direkte Familie an.
 * <p>
 * Die Buttons links und rechts springen zum nächstälteren bzw. nächstjüngeren Geschwister
 * (Eltern und Kinder erreicht man über den Stammbaum oder die Links im Text).
 * Oben rechts öffnet der Stift-Button den Bearbeitungsdialog.
 * Angehörige im Text sind zusätzlich als Links dargestellt.
 */
public class PersonView extends BorderPane {

    /** Zugriff auf die Bilder der Chronik für die Vorschauleiste. */
    public interface ImageSupport {
        /** Alle Bilder, auf denen die Person markiert bzw. mit denen sie verknüpft ist. */
        List<ChronikImage> imagesOf(Person person);

        /** Vorschaubild in der angegebenen Höhe. */
        Image thumbnail(ChronikImage image, double height);

        /** Öffnet die Bilder zum Ansehen und Markieren, beginnend bei {@code index}. */
        void open(List<ChronikImage> images, int index);

        /** Porträt der Person (bzw. Platzhalter) in der angegebenen Höhe, mit Klick- und Kontextmenü-Aktionen. */
        Node portrait(Person person, double height);

        /** Legt einen Ausschnitt des Bildes als Porträt der Person fest (mit Zuschnitt-Dialog). */
        void usePortrait(Person person, ChronikImage image);
    }

    private static final double NAV_BUTTON_WIDTH = 110;
    /** Breite der seitlichen Leisten; bleibt auch bei ausgeblendetem Button erhalten. */
    private static final double SIDE_BAR_WIDTH = 40;

    private final Consumer<Person> navigator;
    private final VBox content = new VBox(16);

    private final Button editButton = editButton();
    private final Button olderSiblingButton = navButton("Geschwister");
    private final Button youngerSiblingButton = navButton("Geschwister");

    /** Höhe des Porträts; Breite im Passbild-Format. */
    private static final double PORTRAIT_HEIGHT = 140;

    private final ImageSupport images;
    private final ThumbnailStrip imageStrip;
    private Person person;
    /** Zeigt einen Ort der Person auf der Karte in der App (Beschriftung wie „Geburt“, Ereignis). */
    private BiConsumer<String, Event> onShowPlace = (what, event) -> openInBrowser(event);

    /**
     * @param navigator wird aufgerufen, wenn zu einem Angehörigen gesprungen werden soll
     * @param onEdit    wird mit der angezeigten Person aufgerufen, wenn „Bearbeiten“ geklickt wird
     * @param images    Porträt oben und Bilder für die Vorschauleiste unten
     */
    public PersonView(Consumer<Person> navigator, Consumer<Person> onEdit, ImageSupport images) {
        this.navigator = navigator;
        this.images = images;
        this.imageStrip = new ThumbnailStrip(images);

        content.setPadding(new Insets(24));
        ScrollPane scroll = new ScrollPane(content);
        scroll.setFitToWidth(true);
        Styles.style(scroll, "person-view-scroll"); // ohne Rahmen, Trennstriche reichen
        setCenter(scroll);

        editButton.setOnAction(e -> onEdit.accept(person));
        olderSiblingButton.setOnAction(e -> navigateTo(person.getOlderSibling()));
        youngerSiblingButton.setOnAction(e -> navigateTo(person.getYoungerSibling()));

        Region spacer = new Region();
        HBox.setHgrow(spacer, Priority.ALWAYS);
        setTop(navBar(spacer, editButton));
        setBottom(imageStrip); // Bilderleiste ganz unten
        setLeft(sideBar(olderSiblingButton, -90));
        setRight(sideBar(youngerSiblingButton, 90));

        showEmpty();
    }

    /** Zeigt die aktuelle Person erneut an (z. B. nach Änderungen an Bildern). */
    public void refresh() {
        show(person);
    }

    public void showEmpty() {
        person = null;
        updateNavButtons();
        imageStrip.show(null);
        content.getChildren().setAll(new Label("Keine Person ausgewählt."));
    }

    public void show(Person person) {
        if (person == null) {
            showEmpty();
            return;
        }
        this.person = person;
        updateNavButtons();
        imageStrip.show(person);
        List<Node> items = new ArrayList<>();

        Label name = new Label(person.getFullName());
        name.setStyle("-fx-font-size: 24px; -fx-font-weight: bold;");
        LocalDate today = LocalDate.now();
        Optional<Age> age = Age.of(person, today);
        // Eine Zeile, z. B. „geb. Müller, 1923–2008, wurde 84 Jahre alt“ oder „* 1976, 50 Jahre alt“
        List<String> parts = new ArrayList<>();
        if (person.getBirthSurname() != null) {
            parts.add("geb. " + person.getBirthSurname());
        }
        String span = PersonFormat.lifespan(person);
        if (!span.isEmpty()) {
            parts.add(span);
        }
        if (age.isPresent()) {
            String ageText = PersonFormat.age(age.get(), parts.isEmpty());
            parts.add(age.get().deceased() ? ageText : ageText + " alt");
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

        items.add(section("Lebensdaten", personalData(person)));
        if (!person.getEducation().isEmpty()) {
            items.add(section("Bildung", activities(person.getEducation(), "Bildung")));
        }
        if (!person.getOccupations().isEmpty()) {
            items.add(section("Beruf", activities(person.getOccupations(), "Beruf")));
        }
        items.add(section("Eltern", parents(person)));
        items.add(section("Geschwister", siblings(person)));
        items.add(section("Partner und Kinder", partnersAndChildren(person)));
        if (!person.getNotes().isEmpty()) {
            items.add(section("Notizen", notes(person)));
        }

        content.getChildren().setAll(items);
    }

    // --- Navigation --------------------------------------------------------

    private void updateNavButtons() {
        editButton.setDisable(person == null);
        showIfPresent(olderSiblingButton, person == null ? null : person.getOlderSibling(), null);
        showIfPresent(youngerSiblingButton, person == null ? null : person.getYoungerSibling(), null);
    }

    /**
     * Blendet den Button aus, wenn es kein Ziel gibt; der Platz bleibt dabei frei.
     *
     * @param text Beschriftung, oder {@code null} für „Bruder“/„Schwester“ je nach Ziel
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
            case MALE -> "Bruder";
            case FEMALE -> "Schwester";
            case UNKNOWN -> "Geschwister";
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

    /** Stift-Symbol (Material Icons „edit“, Apache-Lizenz 2.0), 24 × 24. */
    private static final String PENCIL = "M3 17.25V21h3.75L17.81 9.94l-3.75-3.75L3 17.25z"
            + "M20.71 7.04c.39-.39.39-1.02 0-1.41l-2.34-2.34c-.39-.39-1.02-.39-1.41 0l-1.83 1.83 3.75 3.75 1.83-1.83z";

    /** Button „Bearbeiten“ als Stift-Symbol; der Text steht im Tooltip. */
    private static Button editButton() {
        SVGPath pencil = Styles.style(new SVGPath(), "edit-icon");
        pencil.setContent(PENCIL);
        pencil.setScaleX(0.75);
        pencil.setScaleY(0.75);
        Button button = new Button();
        button.setGraphic(new Group(pencil));
        button.setTooltip(new Tooltip("Bearbeiten"));
        button.setAccessibleText("Bearbeiten");
        return button;
    }

    private static Button navButton(String text) {
        Button button = new Button(text);
        button.setMinWidth(NAV_BUTTON_WIDTH);
        return button;
    }

    /** Seitliche Leiste mit einem um {@code angle} Grad gedrehten Button, vertikal zentriert. */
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
        row = addRow(grid, row, "Geschlecht", text(PersonFormat.sex(person.getSex())));
        row = addRow(grid, row, "Geburt", eventNode("Geburt", person.getBirth()));
        row = addOptionalEvent(grid, row, "Taufe", person.getBaptism());
        row = addOptionalEvent(grid, row, "Erstkommunion", person.getFirstCommunion());
        row = addOptionalEvent(grid, row, "Konfirmation", person.getConfirmation());
        if (person.isDeceased()) {
            row = addRow(grid, row, "Tod", eventNode("Tod", person.getDeath()));
        }
        if (AppSettings.isNameDaysEnabled() && person.getNameDay() != null) {
            addRow(grid, row, "Namenstag", new Label(NameDayField.longText(person.getNameDay())));
        }
        return grid;
    }

    /**
     * Bildung bzw. Berufe: je Eintrag links die Bezeichnung, rechts Einrichtung bzw. Arbeitgeber
     * sowie Zeitraum und Ort (Ort als Kartenlink).
     *
     * @param fallback Beschriftung für Einträge ohne Bezeichnung
     */
    private Node activities(List<Activity> entries, String fallback) {
        // eigene Spaltenbreite: Arten wie „Kindergarten/Kita“ sind länger als die übrigen Beschriftungen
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
                value.getChildren().add(placeholder("keine Angaben"));
            }
            row = addRow(grid, row, entry.name() == null ? fallback : entry.name(), value);
        }
        return grid;
    }

    private Node parents(Person person) {
        if (person.getParentFamilies().isEmpty()) {
            return placeholder("Keine Eltern erfasst.");
        }
        GridPane grid = grid();
        int row = 0;
        for (Family family : person.getParentFamilies()) {
            row = addRow(grid, row, "Vater", parentEntry(family.getHusband()));
            row = addRow(grid, row, "Mutter", parentEntry(family.getWife()));
        }
        return grid;
    }

    /** Elternteil; rot mit Konflikt-Link, wenn dieser „Hat keine Kinder“ angegeben hat. */
    private Node parentEntry(Person parent) {
        if (parent == null || !parent.hasNoChildrenFlag()) {
            return personLink(parent);
        }
        return new VBox(2, conflictPersonLink(parent),
                conflictLink(parent, "laut " + parent.getFullName() + ": „Hat keine Kinder“"));
    }

    private Node siblings(Person person) {
        List<Person> siblings = person.getSiblings();
        if (siblings.isEmpty()) {
            return person.hasNoSiblingsFlag()
                    ? known("Hat keine Geschwister")
                    : placeholder("Keine Geschwister erfasst.");
        }
        VBox box = new VBox(2);
        siblings.forEach(s -> box.getChildren().add(personLink(s)));
        if (person.hasNoSiblingsFlag()) {
            box.getChildren().add(conflictLabel("Hat keine Geschwister"));
            for (Person parent : person.getNoSiblingsConflicts()) {
                box.getChildren().add(conflictLink(parent,
                        "laut " + parent.getFullName() + " gibt es weitere Kinder"));
            }
        }
        return box;
    }

    private Node partnersAndChildren(Person person) {
        if (person.getSpouseFamilies().isEmpty()) {
            return person.hasNoChildrenFlag()
                    ? known("Hat keine Kinder")
                    : placeholder("Keine Partner oder Kinder erfasst.");
        }
        VBox box = new VBox(12);
        List<Person> childConflicts = person.getNoChildrenConflicts();
        if (person.hasNoChildrenFlag()) {
            box.getChildren().add(childConflicts.isEmpty()
                    ? known("Hat keine Kinder")
                    : conflictLabel("Hat keine Kinder"));
        }
        for (Family family : person.getSpouseFamilies()) {
            GridPane grid = grid();
            int row = 0;
            row = addRow(grid, row, "Partner", personLink(family.getPartnerOf(person)));
            row = addOptionalEvent(grid, row, "Verlobung", family.getEngagement());
            row = addOptionalEvent(grid, row, "Heirat", family.getMarriage());
            if (family.isDivorced()) {
                Event divorce = family.getDivorce();
                row = addRow(grid, row, "Scheidung",
                        divorce == null || divorce.isEmpty() ? text("geschieden") : eventNode("Scheidung", divorce));
            }
            VBox children = new VBox(2);
            List<Person> siblingConflicts = family.getNoSiblingsConflicts();
            for (Person child : family.getChildren()) {
                boolean conflict = childConflicts.contains(child) || siblingConflicts.contains(child);
                children.getChildren().add(conflict ? conflictPersonLink(child) : personLink(child));
                if (childConflicts.contains(child)) {
                    children.getChildren().add(conflictLink(child,
                            "widerspricht „Hat keine Kinder“"));
                }
                if (siblingConflicts.contains(child)) {
                    children.getChildren().add(conflictLink(child,
                            "laut " + child.getFullName() + ": „Hat keine Geschwister“"));
                }
            }
            if (children.getChildren().isEmpty()) {
                children.getChildren().add(person.hasNoChildrenFlag() ? known("keine") : placeholder("keine"));
            }
            addRow(grid, row, "Kinder", children);
            box.getChildren().add(grid);
        }
        return box;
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

    // --- Hilfsmethoden -----------------------------------------------------

    private Node personLink(Person person) {
        if (person == null) {
            return placeholder("unbekannt");
        }
        Hyperlink link = new Hyperlink(PersonFormat.nameWithLifespan(person));
        link.setPadding(Insets.EMPTY);
        link.setOnAction(e -> navigator.accept(person));
        return link;
    }

    // --- Konflikte und „bekannt: keine“ -------------------------------------

    /** Bestätigte „keine“-Angabe – normal dargestellt, im Gegensatz zu „nicht erfasst“. */
    private static Label known(String text) {
        return new Label(text);
    }

    private static Label conflictLabel(String text) {
        return Styles.label(text, Styles.CONFLICT);
    }

    /** Person als roter Link (Eintrag ist Teil eines Konflikts). */
    private Node conflictPersonLink(Person person) {
        Hyperlink link = (Hyperlink) personLink(person);
        Styles.style(link, Styles.CONFLICT);
        return link;
    }

    /** Roter Link „⚠ Konflikt: …“, der zum widersprechenden Eintrag springt. */
    private Node conflictLink(Person other, String detail) {
        Hyperlink link = new Hyperlink("⚠ Konflikt: " + detail);
        link.setPadding(Insets.EMPTY);
        Styles.style(link, Styles.CONFLICT);
        link.setTooltip(new Tooltip("Zu " + PersonFormat.nameWithLifespan(other) + " springen"));
        link.setOnAction(e -> navigator.accept(other));
        return link;
    }

    /**
     * Datum und Ort; der Ort ist ein Link, der ihn auf der Karte in der App zeigt
     * (Rechtsklick: auch im Browser).
     *
     * @param what Art des Ereignisses für die Karte, z. B. „Geburt“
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
                ? String.format(Locale.GERMANY, "\nKoordinaten: %.5f, %.5f", event.latitude(), event.longitude())
                : "";
        place.setTooltip(new Tooltip("Auf der Karte zeigen" + where));
        MenuItem show = new MenuItem("Auf Karte zeigen");
        show.setOnAction(e -> onShowPlace.accept(what, event));
        MenuItem browser = new MenuItem("Im Browser öffnen (" + AppSettings.getMapService() + ")");
        browser.setOnAction(e -> openInBrowser(event));
        MenuItem copy = new MenuItem("Ort kopieren");
        copy.setOnAction(e -> {
            ClipboardContent content = new ClipboardContent();
            content.putString(event.place());
            Clipboard.getSystemClipboard().setContent(content);
        });
        place.setContextMenu(new ContextMenu(show, browser, copy));

        Label prefix = new Label(date.isEmpty() ? "in " : date + " in ");
        prefix.setMinWidth(Region.USE_PREF_SIZE);
        HBox box = new HBox(prefix, place);
        box.setAlignment(Pos.BASELINE_LEFT);
        return box;
    }

    /** Klick auf einen Ort: zeigt ihn auf der Karte in der App (statt im Browser). */
    public void setOnShowPlace(BiConsumer<String, Event> handler) {
        onShowPlace = handler;
    }

    private static void openInBrowser(Event event) {
        Browser.open(AppSettings.getMapService().url(event));
    }

    private static String event(Event event) {
        if (event == null || event.isEmpty()) {
            return "unbekannt";
        }
        String date = GedcomDateFormatter.format(event.date());
        if (event.place() == null) {
            return date;
        }
        return date.isEmpty() ? "in " + event.place() : date + " in " + event.place();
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

    /** Zeile nur, wenn das Ereignis erfasst ist. */
    private int addOptionalEvent(GridPane grid, int row, String label, Event event) {
        return event == null ? row : addRow(grid, row, label, eventNode(label, event));
    }

    private static int addRow(GridPane grid, int row, String label, Node value) {
        Label key = Styles.label(label + ":", Styles.SECONDARY);
        grid.addRow(row, key, value);
        GridPane.setValignment(key, VPos.TOP);
        return row + 1;
    }

    private static Label text(String value) {
        Label label = new Label(value);
        label.setWrapText(true);
        return label;
    }

    private static Label placeholder(String value) {
        return Styles.placeholder(value);
    }
}
