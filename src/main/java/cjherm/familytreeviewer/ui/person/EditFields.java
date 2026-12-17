package cjherm.familytreeviewer.ui.person;

import cjherm.familytreeviewer.texts.Texts;
import cjherm.familytreeviewer.ui.common.Styles;
import cjherm.familytreeviewer.ui.format.GedcomDateFormatter;
import javafx.scene.control.Label;
import javafx.scene.control.TextField;

/** Helpers shared by the parts of the person edit dialog. */
final class EditFields {

    private EditFields() {
    }

    /** Row label "Text:" on the left of the dialog's grid. */
    static Label label(String text) {
        return Styles.label(Texts.get("common.label", text), Styles.SECONDARY);
    }

    /**
     * Converts the input to GEDCOM format. If the field was not changed, the original value
     * is kept exactly (also for formats the display simplifies).
     */
    static String date(TextField field, String originalDate) {
        if (field.getText().equals(GedcomDateFormatter.format(originalDate))) {
            return originalDate;
        }
        return GedcomDateFormatter.toGedcom(field.getText());
    }

    static String nullToEmpty(String value) {
        return value == null ? "" : value;
    }

    static String emptyToNull(String value) {
        return value == null || value.isBlank() ? null : value.trim();
    }
}
