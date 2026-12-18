package cjherm.familytreeviewer.ui.person;

import cjherm.familytreeviewer.texts.Texts;
import javafx.scene.control.Button;
import javafx.scene.control.TextArea;
import javafx.scene.layout.VBox;

import java.util.ArrayList;
import java.util.List;

/** The notes of a person in the edit dialog: one text area per note, plus "Add note". */
final class NotesField extends VBox {

    private final VBox areasBox = new VBox(8);
    private final List<TextArea> areas = new ArrayList<>();

    NotesField(List<String> notes) {
        super(8);
        notes.forEach(this::addArea);
        Button add = new Button(Texts.get("personEdit.addNote"));
        add.setOnAction(e -> addArea("").requestFocus());
        getChildren().addAll(areasBox, add);
    }

    private record State(List<TextArea> areas, List<String> texts) {
    }

    /** Snapshot for undo (opaque). */
    Object state() {
        return new State(List.copyOf(areas), values());
    }

    void restore(Object snapshot) {
        State state = (State) snapshot;
        areas.clear();
        areas.addAll(state.areas());
        areasBox.getChildren().setAll(state.areas());
        for (int i = 0; i < areas.size(); i++) {
            areas.get(i).setText(state.texts().get(i));
        }
    }

    void saveDraft(EditDraft draft, String key) {
        draft.put(key + ".count", areas.size());
        for (int i = 0; i < areas.size(); i++) {
            draft.put(key + "." + i, areas.get(i).getText());
        }
    }

    void loadDraft(EditDraft draft, String key) {
        int count = draft.count(key + ".count");
        while (areas.size() < count) {
            addArea("");
        }
        for (int i = 0; i < areas.size(); i++) {
            areas.get(i).setText(i < count ? draft.text(key + "." + i) : "");
        }
    }

    List<String> values() {
        return areas.stream().map(TextArea::getText).toList();
    }

    private TextArea addArea(String text) {
        TextArea area = new TextArea(text);
        area.setWrapText(true);
        area.setPrefRowCount(3);
        area.setPromptText(Texts.get("personEdit.notePrompt"));
        areas.add(area);
        areasBox.getChildren().add(area);
        return area;
    }
}
