package cjherm.familytreeviewer.ui.person;

import cjherm.familytreeviewer.model.Event;
import cjherm.familytreeviewer.texts.Texts;
import cjherm.familytreeviewer.ui.common.PlaceField;
import cjherm.familytreeviewer.ui.format.GedcomDateFormatter;
import javafx.scene.control.TextField;
import javafx.scene.layout.GridPane;

import static cjherm.familytreeviewer.ui.person.EditFields.label;

/** Date and place of an event (baptism, marriage, …) in the person edit dialog. */
final class EventFields {

    final TextField date = new TextField();
    final PlaceField place;
    private final String originalDate;

    EventFields(Event event) {
        originalDate = event == null ? null : event.date();
        date.setText(GedcomDateFormatter.format(originalDate));
        place = new PlaceField(event == null ? null : event.place());
        date.setPromptText(Texts.get("personEdit.date"));
    }

    int addTo(GridPane grid, int row, String text) {
        grid.add(label(text), 0, row);
        grid.add(date, 1, row);
        grid.add(place, 2, row, 2, 1);
        return row + 1;
    }

    /** The input, or {@code null} if date and place are empty. */
    Event value() {
        String d = EditFields.date(date, originalDate);
        String p = place.getValue();
        return d == null && p == null ? null : new Event(d, p);
    }
}
