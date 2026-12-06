package de.familytreeviewer.ui;

import de.familytreeviewer.model.Event;
import de.familytreeviewer.model.ChronikImage;
import de.familytreeviewer.model.Family;
import de.familytreeviewer.model.Person;
import javafx.geometry.Insets;
import javafx.geometry.Pos;
import javafx.scene.Group;
import javafx.scene.Node;
import javafx.scene.control.Button;
import javafx.scene.control.Hyperlink;
import javafx.scene.control.Label;
import javafx.scene.control.ScrollPane;
import javafx.scene.control.Separator;
import javafx.scene.control.Tooltip;
import javafx.scene.image.Image;
import javafx.scene.image.ImageView;
import javafx.scene.layout.BorderPane;
import javafx.scene.layout.ColumnConstraints;
import javafx.scene.layout.GridPane;
import javafx.scene.layout.HBox;
import javafx.scene.layout.Priority;
import javafx.scene.layout.Region;
import javafx.scene.layout.StackPane;
import javafx.scene.layout.VBox;

import java.util.ArrayList;
import java.util.List;
import java.util.function.Consumer;

/**
 * Zeigt die Daten einer Person und ihre direkte Familie an.
 * <p>
 * Oben springen „Mutter“ und „Vater“ zum jeweiligen Elternteil, unten „Kinder“ zum
 * erstgeborenen Kind, links zum nächstälteren und rechts zum nächstjüngeren Geschwister.
 * Oben rechts öffnet „Bearbeiten“ den Bearbeitungsdialog.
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
    }

    private static final double THUMB_HEIGHT = 72;

    private static final double NAV_BUTTON_WIDTH = 110;
    /** Breite der seitlichen Leisten; bleibt auch bei ausgeblendetem Button erhalten. */
    private static final double SIDE_BAR_WIDTH = 40;

    private final Consumer<Person> navigator;
    private final VBox content = new VBox(16);

    private final Button motherButton = navButton("Mutter");
    private final Button fatherButton = navButton("Vater");
    private final Button childrenButton = navButton("Kinder");
    private final Button editButton = navButton("Bearbeiten");
    private final Button olderSiblingButton = navButton("Geschwister");
    private final Button youngerSiblingButton = navButton("Geschwister");

    private Person person;
    private final ImageSupport images;
    private final VBox imageStrip = new VBox(4);

    /**
     * @param navigator wird aufgerufen, wenn zu einem Angehörigen gesprungen werden soll
     * @param onEdit    wird mit der angezeigten Person aufgerufen, wenn „Bearbeiten“ geklickt wird
     */
    public PersonView(Consumer<Person> navigator, Consumer<Person> onEdit, ImageSupport images) {
        this.navigator = navigator;
        this.images = images;

        content.setPadding(new Insets(24));
        ScrollPane scroll = new ScrollPane(content);
        scroll.setFitToWidth(true);
        setCenter(scroll);

        motherButton.setOnAction(e -> navigateTo(person.getMother()));
        fatherButton.setOnAction(e -> navigateTo(person.getFather()));
        childrenButton.setOnAction(e -> navigateTo(person.getEldestChild()));
        editButton.setOnAction(e -> onEdit.accept(person));
        olderSiblingButton.setOnAction(e -> navigateTo(person.getOlderSibling()));
        youngerSiblingButton.setOnAction(e -> navigateTo(person.getYoungerSibling()));

        Region spacer = new Region();
        HBox.setHgrow(spacer, Priority.ALWAYS);
        setTop(navBar(motherButton, fatherButton, spacer, editButton));
        imageStrip.setPadding(new Insets(6, 12, 2, 12));
        imageStrip.setStyle("-fx-background-color: -fx-background; -fx-border-color: #ddd transparent transparent transparent;");
        setBottom(new VBox(imageStrip, navBar(childrenButton)));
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
        updateImageStrip();
        content.getChildren().setAll(new Label("Keine Person ausgewählt."));
    }

    public void show(Person person) {
        if (person == null) {
            showEmpty();
            return;
        }
        this.person = person;
        updateNavButtons();
        updateImageStrip();
        List<Node> items = new ArrayList<>();

        Label name = new Label(person.getFullName());
        name.setStyle("-fx-font-size: 24px; -fx-font-weight: bold;");
        Label lifespan = new Label(PersonFormat.lifespan(person));
        lifespan.setStyle("-fx-text-fill: #666;");
        items.add(new VBox(2, name, lifespan));

        items.add(section("Lebensdaten", personalData(person)));
        items.add(section("Eltern", parents(person)));
        items.add(section("Geschwister", siblings(person)));
        items.add(section("Partner und Kinder", partnersAndChildren(person)));
        if (!person.getNotes().isEmpty()) {
            items.add(section("Notizen", notes(person)));
        }

        content.getChildren().setAll(items);
    }

    // --- Bilder --------------------------------------------------------------

    /** Waagerechte Leiste mit Vorschaubildern aller Bilder, auf denen die Person markiert ist. */
    private void updateImageStrip() {
        imageStrip.getChildren().clear();
        if (person == null) {
            return;
        }
        List<ChronikImage> list = images.imagesOf(person);
        Label heading = new Label(list.isEmpty() ? "Bilder" : "Bilder (" + list.size() + ")");
        heading.setStyle("-fx-font-weight: bold;");
        imageStrip.getChildren().add(heading);
        if (list.isEmpty()) {
            imageStrip.getChildren().add(placeholder("Keine Bilder verknüpft. "
                    + "Bilder lassen sich über „Bearbeiten“ hinzufügen."));
            return;
        }
        HBox thumbs = new HBox(8);
        thumbs.setAlignment(Pos.CENTER_LEFT);
        for (int i = 0; i < list.size(); i++) {
            ChronikImage image = list.get(i);
            int index = i;
            ImageView view = new ImageView(images.thumbnail(image, THUMB_HEIGHT));
            view.setFitHeight(THUMB_HEIGHT);
            view.setPreserveRatio(true);
            StackPane frame = new StackPane(view);
            frame.setMinHeight(THUMB_HEIGHT);
            frame.setStyle("-fx-border-color: #bbb;");
            frame.setCursor(javafx.scene.Cursor.HAND);
            Tooltip.install(frame, new Tooltip((image.title() != null ? image.title() : "ohne Titel")
                    + "\nKlicken zum Ansehen und Markieren"));
            frame.setOnMouseClicked(e -> images.open(list, index));
            thumbs.getChildren().add(frame);
        }
        ScrollPane scroll = new ScrollPane(thumbs);
        scroll.setVbarPolicy(ScrollPane.ScrollBarPolicy.NEVER);
        scroll.setHbarPolicy(ScrollPane.ScrollBarPolicy.AS_NEEDED);
        scroll.setPrefViewportHeight(THUMB_HEIGHT + 4);
        scroll.setStyle("-fx-background-color: transparent;");
        imageStrip.getChildren().add(scroll);
    }

    // --- Navigation --------------------------------------------------------

    private void updateNavButtons() {
        editButton.setDisable(person == null);
        motherButton.setDisable(person == null || person.getMother() == null);
        fatherButton.setDisable(person == null || person.getFather() == null);
        showIfPresent(childrenButton, person == null ? null : person.getEldestChild(), "Kinder");
        showIfPresent(olderSiblingButton, person == null ? null : person.getOlderSibling(), null);
        showIfPresent(youngerSiblingButton, person == null ? null : person.getYoungerSibling(), null);
        motherButton.setTooltip(tooltip(person == null ? null : person.getMother()));
        fatherButton.setTooltip(tooltip(person == null ? null : person.getFather()));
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
        row = addRow(grid, row, "Geburt", text(event(person.getBirth())));
        if (person.isDeceased()) {
            row = addRow(grid, row, "Tod", text(event(person.getDeath())));
        }
        if (person.getOccupation() != null) {
            addRow(grid, row, "Beruf", text(person.getOccupation()));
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
            if (family.getMarriage() != null) {
                row = addRow(grid, row, "Heirat", text(event(family.getMarriage())));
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

    private static final String CONFLICT_STYLE = "-fx-text-fill: #c62828; -fx-font-weight: bold;";

    /** Bestätigte „keine“-Angabe – normal dargestellt, im Gegensatz zu „nicht erfasst“. */
    private static Label known(String text) {
        return new Label(text);
    }

    private static Label conflictLabel(String text) {
        Label label = new Label(text);
        label.setStyle(CONFLICT_STYLE);
        return label;
    }

    /** Person als roter Link (Eintrag ist Teil eines Konflikts). */
    private Node conflictPersonLink(Person person) {
        Hyperlink link = (Hyperlink) personLink(person);
        link.setStyle(CONFLICT_STYLE);
        return link;
    }

    /** Roter Link „⚠ Konflikt: …“, der zum widersprechenden Eintrag springt. */
    private Node conflictLink(Person other, String detail) {
        Hyperlink link = new Hyperlink("⚠ Konflikt: " + detail);
        link.setPadding(Insets.EMPTY);
        link.setStyle(CONFLICT_STYLE);
        link.setTooltip(new Tooltip("Zu " + PersonFormat.nameWithLifespan(other) + " springen"));
        link.setOnAction(e -> navigator.accept(other));
        return link;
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

    private static int addRow(GridPane grid, int row, String label, Node value) {
        Label key = new Label(label + ":");
        key.setStyle("-fx-text-fill: #666;");
        grid.addRow(row, key, value);
        GridPane.setValignment(key, javafx.geometry.VPos.TOP);
        return row + 1;
    }

    private static Label text(String value) {
        Label label = new Label(value);
        label.setWrapText(true);
        return label;
    }

    private static Label placeholder(String value) {
        Label label = new Label(value);
        label.setStyle("-fx-text-fill: #999; -fx-font-style: italic;");
        return label;
    }
}
