package cjherm.familytreeviewer.ui.person;

import cjherm.familytreeviewer.model.Person;
import cjherm.familytreeviewer.texts.Texts;
import cjherm.familytreeviewer.ui.common.Styles;
import cjherm.familytreeviewer.ui.format.LifeText;
import javafx.scene.control.Button;
import javafx.scene.control.Label;
import javafx.scene.control.TextArea;
import javafx.scene.layout.VBox;

/**
 * The text about the life in the edit dialog. It starts with the text made from the data; only a changed one is
 * stored as the user's own, so an untouched text goes on following the data.
 */
final class LifeTextField extends VBox {

    private final String automatic;
    private final TextArea area = new TextArea();
    private final Label hint = Styles.hint("");
    private final Button reset = new Button(Texts.get("personEdit.lifeTextReset"));

    LifeTextField(Person person) {
        super(6);
        automatic = LifeText.of(person);
        area.setWrapText(true);
        area.setPrefRowCount(5);
        area.setPromptText(Texts.get("personEdit.lifeTextPrompt"));
        hint.setWrapText(true);
        reset.setOnAction(e -> area.setText(automatic));
        area.textProperty().addListener((obs, old, text) -> update());
        area.setText(LifeText.shown(person));
        update();
        getChildren().addAll(area, hint, reset);
    }

    private void update() {
        boolean own = !value().isEmpty();
        hint.setText(Texts.get(own ? "personEdit.lifeTextOwn" : "personEdit.lifeTextAutomatic"));
        boolean resettable = !area.getText().equals(automatic);
        reset.setVisible(resettable);
        reset.setManaged(resettable);
    }

    /** The user's own text; empty if the field is empty or still has the text made from the data. */
    String value() {
        return ownText(area.getText(), automatic);
    }

    static String ownText(String text, String automatic) {
        String trimmed = text == null ? "" : text.trim();
        return trimmed.equals(automatic.trim()) ? "" : trimmed;
    }

    /** Snapshot for undo. */
    String state() {
        return area.getText();
    }

    void restore(String state) {
        area.setText(state);
    }

    void saveDraft(EditDraft draft, String key) {
        draft.put(key + ".included", true); // empty values are not kept in a draft
        draft.put(key, value());
    }

    /** A draft without the text (saved while it was switched off in the settings) leaves the field as it is. */
    void loadDraft(EditDraft draft, String key) {
        if (draft.flag(key + ".included")) {
            area.setText(draft.get(key) == null ? automatic : draft.text(key));
        }
    }
}
