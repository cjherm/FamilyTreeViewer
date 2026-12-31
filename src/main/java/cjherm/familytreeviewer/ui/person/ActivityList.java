package cjherm.familytreeviewer.ui.person;

import cjherm.familytreeviewer.model.Activity;
import cjherm.familytreeviewer.model.PlaceSuggestions;
import cjherm.familytreeviewer.texts.Texts;
import cjherm.familytreeviewer.ui.common.PlaceField;
import cjherm.familytreeviewer.ui.common.Styles;
import cjherm.familytreeviewer.ui.format.GedcomDateFormatter;
import javafx.geometry.VPos;
import javafx.scene.Node;
import javafx.scene.control.Button;
import javafx.scene.control.ComboBox;
import javafx.scene.control.Label;
import javafx.scene.control.TextField;
import javafx.scene.control.Tooltip;
import javafx.scene.layout.GridPane;
import javafx.scene.layout.HBox;
import javafx.scene.layout.Priority;
import javafx.scene.layout.VBox;

import java.util.ArrayList;
import java.util.List;

import static cjherm.familytreeviewer.ui.person.EditFields.emptyToNull;
import static cjherm.familytreeviewer.ui.person.EditFields.label;
import static cjherm.familytreeviewer.ui.person.EditFields.nullToEmpty;

/** List of education stages or occupations in the person edit dialog, with "Add …" and ✕ per entry. */
final class ActivityList {

    private final List<String> suggestions;
    private final String namePrompt;
    private final String agencyPrompt;
    private final PlaceSuggestions places;
    private final VBox box = new VBox(10);
    private final List<Entry> entries = new ArrayList<>();

    /** @param suggestions suggestions for the name (freely editable); empty = plain text field */
    ActivityList(List<String> suggestions, String namePrompt, String agencyPrompt, PlaceSuggestions places) {
        this.places = places;
        this.suggestions = suggestions;
        this.namePrompt = namePrompt;
        this.agencyPrompt = agencyPrompt;
    }

    /** Adds an entry, empty for {@code null}. */
    void add(Activity activity) {
        addEntry(activity);
    }

    private Entry addEntry(Activity activity) {
        Entry entry = new Entry(activity, suggestions, namePrompt, agencyPrompt, places);
        entry.remove.setOnAction(e -> {
            entries.remove(entry);
            box.getChildren().remove(entry.box);
        });
        entries.add(entry);
        box.getChildren().add(entry.box);
        return entry;
    }

    int addTo(GridPane grid, int row, String text, String addText, String hint) {
        Button addButton = new Button(addText);
        addButton.setOnAction(e -> addEntry(null).name.requestFocus());
        Label label = label(text);
        GridPane.setValignment(label, VPos.TOP);
        grid.add(label, 0, row);
        grid.add(new VBox(8, box, addButton, Styles.hint(hint)), 1, row, 3, 1);
        return row + 1;
    }

    /** The entries (the same objects, so removed ones come back with their original values) and their texts. */
    private record State(List<Entry> entries, List<EntryState> texts) {
    }

    private record EntryState(String name, String agency, String date, PlaceField.State place) {
    }

    /** Snapshot for undo (opaque). */
    Object state() {
        return new State(List.copyOf(entries), entries.stream().map(e -> new EntryState(e.name.getText(),
                e.agency.getText(), e.date.getText(), e.place.state())).toList());
    }

    void restore(Object snapshot) {
        State state = (State) snapshot;
        entries.clear();
        entries.addAll(state.entries());
        box.getChildren().setAll(state.entries().stream().map(e -> e.box).toList());
        for (int i = 0; i < state.entries().size(); i++) {
            Entry entry = state.entries().get(i);
            EntryState texts = state.texts().get(i);
            entry.name.setText(texts.name());
            entry.agency.setText(texts.agency());
            entry.date.setText(texts.date());
            entry.place.restore(texts.place());
        }
    }

    void saveDraft(EditDraft draft, String key) {
        draft.put(key + ".count", entries.size());
        for (int i = 0; i < entries.size(); i++) {
            Entry entry = entries.get(i);
            draft.put(key + "." + i + ".name", entry.name.getText());
            draft.put(key + "." + i + ".agency", entry.agency.getText());
            draft.put(key + "." + i + ".date", entry.date.getText());
            draft.put(key + "." + i + ".place", entry.place.state());
        }
    }

    /** Takes over the saved entries; the existing ones are reused in order (they keep their original date). */
    void loadDraft(EditDraft draft, String key) {
        int count = draft.count(key + ".count");
        while (entries.size() > count) {
            Entry last = entries.remove(entries.size() - 1);
            box.getChildren().remove(last.box);
        }
        while (entries.size() < count) {
            addEntry(null);
        }
        for (int i = 0; i < count; i++) {
            Entry entry = entries.get(i);
            entry.name.setText(draft.text(key + "." + i + ".name"));
            entry.agency.setText(draft.text(key + "." + i + ".agency"));
            entry.date.setText(draft.text(key + "." + i + ".date"));
            entry.place.restore(draft.place(key + "." + i + ".place"));
        }
    }

    List<Activity> values() {
        return entries.stream().map(Entry::value).toList();
    }

    /** One entry: name (type or occupation), institution or employer, period, place. */
    private static final class Entry {
        /** Input field of the name: a ComboBox editor (with suggestions) or a text field. */
        private final TextField name;
        private final TextField agency = new TextField();
        private final TextField date = new TextField();
        private final PlaceField place;
        private final Button remove = new Button("✕");
        private final String originalDate;
        private final VBox box;

        Entry(Activity activity, List<String> suggestions, String namePrompt, String agencyPrompt,
              PlaceSuggestions places) {
            Node nameNode;
            if (suggestions.isEmpty()) {
                name = new TextField();
                name.setPrefColumnCount(14);
                name.setPromptText(namePrompt);
                nameNode = name;
            } else {
                ComboBox<String> type = new ComboBox<>();
                type.getItems().setAll(suggestions);
                type.setEditable(true);
                type.setPromptText(namePrompt);
                type.setPrefWidth(180);
                name = type.getEditor();
                nameNode = type;
            }
            agency.setPromptText(agencyPrompt);
            date.setPromptText(Texts.get("personEdit.period"));
            place = new PlaceField(activity == null ? null : activity.place(), places);
            remove.setTooltip(new Tooltip(Texts.get("personEdit.removeEntry")));
            originalDate = activity == null ? null : activity.date();
            if (activity != null) {
                name.setText(nullToEmpty(activity.name()));
                agency.setText(nullToEmpty(activity.agency()));
                date.setText(GedcomDateFormatter.format(activity.date()));
            }
            HBox first = new HBox(8, nameNode, agency);
            VBox dateCell = EditFields.dateCell(date, originalDate);
            HBox second = new HBox(8, dateCell, place, remove);
            HBox.setHgrow(agency, Priority.ALWAYS);
            HBox.setHgrow(place, Priority.ALWAYS);
            date.setPrefColumnCount(11);
            box = new VBox(6, first, second);
        }

        Activity value() {
            return new Activity(emptyToNull(name.getText()), emptyToNull(agency.getText()),
                    EditFields.date(date, originalDate), place.getValue());
        }
    }
}
