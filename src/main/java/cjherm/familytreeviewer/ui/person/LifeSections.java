package cjherm.familytreeviewer.ui.person;

import cjherm.familytreeviewer.model.Activity;
import cjherm.familytreeviewer.model.Event;
import cjherm.familytreeviewer.model.Person;
import cjherm.familytreeviewer.texts.Texts;
import cjherm.familytreeviewer.ui.format.PersonFormat;
import javafx.scene.Node;
import javafx.scene.control.Label;
import javafx.scene.layout.GridPane;
import javafx.scene.layout.VBox;

import java.util.List;

import static cjherm.familytreeviewer.ui.person.PersonViewParts.addRow;
import static cjherm.familytreeviewer.ui.person.PersonViewParts.grid;
import static cjherm.familytreeviewer.ui.person.PersonViewParts.text;

/** The sections of the person page about the person's own life: personal data, education, occupation, notes. */
final class LifeSections {

    private final PersonViewParts parts;

    LifeSections(PersonViewParts parts) {
        this.parts = parts;
    }

    /** @param nameDays whether name days are switched on in the settings */
    Node personalData(Person person, boolean nameDays) {
        GridPane grid = grid();
        int row = 0;
        for (PersonRows.DataRow dataRow : PersonRows.dataRows(person, nameDays)) {
            row = switch (dataRow) {
                case SEX -> addRow(grid, row, Texts.get("personView.sex"), text(PersonFormat.sex(person.getSex())));
                case BIRTH -> parts.addEvent(grid, row, Texts.get("event.birth"), person.getBirth());
                case BAPTISM -> parts.addEvent(grid, row, Texts.get("event.baptism"), person.getBaptism());
                case FIRST_COMMUNION ->
                        parts.addEvent(grid, row, Texts.get("event.firstCommunion"), person.getFirstCommunion());
                case CONFIRMATION ->
                        parts.addEvent(grid, row, Texts.get("event.confirmation"), person.getConfirmation());
                case DEATH -> addRow(grid, row, Texts.get("event.death"), PersonRows.recorded(person.getDeath())
                        ? parts.eventNode(Texts.get("event.death"), person.getDeath())
                        : text(Texts.get("personView.deceased")));
                case NAME_DAY -> addRow(grid, row, Texts.get("personView.nameDay"),
                        new Label(NameDayField.longText(person.getNameDay())));
            };
        }
        return grid;
    }

    /**
     * Education or occupations: per entry the name on the left, institution or employer plus
     * period and place on the right (place as a map link).
     *
     * @param fallback label for entries without a name
     */
    Node activities(List<Activity> entries, String fallback) {
        // own column width: types such as "Kindergarten/Kita" are longer than the other labels
        GridPane grid = new GridPane();
        grid.setHgap(16);
        grid.setVgap(8);
        int row = 0;
        for (Activity entry : entries) {
            String name = entry.name() == null ? fallback : entry.name();
            VBox value = new VBox(2);
            if (entry.agency() != null) {
                value.getChildren().add(text(entry.agency()));
            }
            if (entry.date() != null || entry.place() != null) {
                value.getChildren().add(parts.eventNode(name, new Event(entry.date(), entry.place())));
            }
            if (value.getChildren().isEmpty()) {
                // only the name (e.g. "Engineer"): as normal text, not as an empty "Engineer:" row
                grid.add(text(name), 0, row++, 2, 1);
                continue;
            }
            row = addRow(grid, row, name, value);
        }
        return grid;
    }

    Node notes(Person person) {
        VBox box = new VBox(8);
        for (String note : person.getNotes()) {
            Label label = new Label(note);
            label.setWrapText(true);
            box.getChildren().add(label);
        }
        return box;
    }
}
