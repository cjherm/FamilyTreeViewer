package cjherm.familytreeviewer.ui.person;

import cjherm.familytreeviewer.model.Event;
import cjherm.familytreeviewer.model.PlaceSuggestions;
import cjherm.familytreeviewer.texts.Texts;
import cjherm.familytreeviewer.ui.common.PlaceField;
import cjherm.familytreeviewer.ui.format.GedcomDateFormatter;
import javafx.scene.control.TextField;
import javafx.scene.layout.GridPane;
import javafx.scene.layout.VBox;

import static cjherm.familytreeviewer.ui.person.EditFields.label;

/** Date and place of an event (baptism, marriage, …) in the person edit dialog. */
final class EventFields {

    final TextField date = new TextField();
    final PlaceField place;
    private final String originalDate;
    private final VBox dateCell;

    EventFields(Event event, PlaceSuggestions places) {
        originalDate = event == null ? null : event.date();
        date.setText(GedcomDateFormatter.format(originalDate));
        place = new PlaceField(event == null ? null : event.place(), places);
        date.setPromptText(Texts.get("personEdit.date"));
        dateCell = EditFields.dateCell(date, originalDate);
    }

    /** The date field with its hint for a wrong date, to put into the grid. */
    VBox dateCell() {
        return dateCell;
    }

    int addTo(GridPane grid, int row, String text) {
        grid.add(label(text), 0, row);
        grid.add(dateCell, 1, row);
        grid.add(place, 2, row, 2, 1);
        return row + 1;
    }

    /** The typed texts, for undo. */
    record State(String date, PlaceField.State place) {
    }

    State state() {
        return new State(date.getText(), place.state());
    }

    void restore(State state) {
        date.setText(state.date());
        place.restore(state.place());
    }

    void saveDraft(EditDraft draft, String key) {
        draft.put(key + ".date", date.getText());
        draft.put(key + ".place", place.state());
    }

    void loadDraft(EditDraft draft, String key) {
        date.setText(draft.text(key + ".date"));
        place.restore(draft.place(key + ".place"));
    }

    /** The input, or {@code null} if date and place are empty. */
    Event value() {
        String d = EditFields.date(date, originalDate);
        String p = place.getValue();
        return d == null && p == null ? null : new Event(d, p);
    }
}
