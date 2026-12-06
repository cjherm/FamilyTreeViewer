package de.familytreeviewer.ui;

import de.familytreeviewer.model.Event;
import de.familytreeviewer.model.Family;
import de.familytreeviewer.model.Person;
import javafx.geometry.Insets;
import javafx.scene.Node;
import javafx.scene.control.Hyperlink;
import javafx.scene.control.Label;
import javafx.scene.control.Separator;
import javafx.scene.layout.ColumnConstraints;
import javafx.scene.layout.GridPane;
import javafx.scene.layout.VBox;

import java.util.ArrayList;
import java.util.LinkedHashSet;
import java.util.List;
import java.util.Set;
import java.util.function.Consumer;

/**
 * Zeigt die Daten einer Person und ihre direkte Familie an.
 * Angehörige sind als Links dargestellt und führen zu deren Ansicht.
 */
public class PersonView extends VBox {

    private final Consumer<Person> navigator;

    /** @param navigator wird aufgerufen, wenn ein Angehöriger angeklickt wird */
    public PersonView(Consumer<Person> navigator) {
        super(16);
        this.navigator = navigator;
        setPadding(new Insets(24));
        showEmpty();
    }

    public void showEmpty() {
        getChildren().setAll(new Label("Keine Person ausgewählt."));
    }

    public void show(Person person) {
        if (person == null) {
            showEmpty();
            return;
        }
        List<Node> content = new ArrayList<>();

        Label name = new Label(person.getFullName());
        name.setStyle("-fx-font-size: 24px; -fx-font-weight: bold;");
        Label lifespan = new Label(PersonFormat.lifespan(person));
        lifespan.setStyle("-fx-text-fill: #666;");
        content.add(new VBox(2, name, lifespan));

        content.add(section("Lebensdaten", personalData(person)));
        content.add(section("Eltern", parents(person)));
        content.add(section("Geschwister", siblings(person)));
        content.add(section("Partner und Kinder", partnersAndChildren(person)));
        if (!person.getNotes().isEmpty()) {
            content.add(section("Notizen", notes(person)));
        }

        getChildren().setAll(content);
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
            row = addRow(grid, row, "Vater", personLink(family.getHusband()));
            row = addRow(grid, row, "Mutter", personLink(family.getWife()));
        }
        return grid;
    }

    private Node siblings(Person person) {
        Set<Person> siblings = new LinkedHashSet<>();
        for (Family family : person.getParentFamilies()) {
            siblings.addAll(family.getChildren());
        }
        siblings.remove(person);
        if (siblings.isEmpty()) {
            return placeholder("Keine Geschwister erfasst.");
        }
        VBox box = new VBox(2);
        siblings.forEach(s -> box.getChildren().add(personLink(s)));
        return box;
    }

    private Node partnersAndChildren(Person person) {
        if (person.getSpouseFamilies().isEmpty()) {
            return placeholder("Keine Partner oder Kinder erfasst.");
        }
        VBox box = new VBox(12);
        for (Family family : person.getSpouseFamilies()) {
            GridPane grid = grid();
            int row = 0;
            row = addRow(grid, row, "Partner", personLink(family.getPartnerOf(person)));
            if (family.getMarriage() != null) {
                row = addRow(grid, row, "Heirat", text(event(family.getMarriage())));
            }
            VBox children = new VBox(2);
            family.getChildren().forEach(c -> children.getChildren().add(personLink(c)));
            if (children.getChildren().isEmpty()) {
                children.getChildren().add(placeholder("keine"));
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
