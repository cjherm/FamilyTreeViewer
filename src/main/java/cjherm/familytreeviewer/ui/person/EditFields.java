package cjherm.familytreeviewer.ui.person;

import java.time.LocalDate;
import java.util.function.BooleanSupplier;
import java.util.function.Supplier;
import javafx.scene.layout.VBox;
import javafx.scene.Node;
import cjherm.familytreeviewer.texts.Texts;
import cjherm.familytreeviewer.ui.common.Styles;
import cjherm.familytreeviewer.ui.format.GedcomDateFormatter;
import javafx.scene.control.Label;
import javafx.scene.control.TextField;

/** Helpers shared by the parts of the person edit dialog; the date field also by the media windows. */
public final class EditFields {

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
    public static String date(TextField field, String originalDate) {
        if (field.getText().equals(GedcomDateFormatter.format(originalDate))) {
            return originalDate;
        }
        return GedcomDateFormatter.toGedcom(field.getText());
    }

    /** Key in a date field's properties: its check (see {@link #dateCell}). */
    private static final String DATE_CHECK = "dateCheck";

    /**
     * The date field with a red hint below it while the input is no date (see
     * {@link GedcomDateFormatter#isValidInput}) or lies in the future (see {@link GedcomDateFormatter#isInFuture});
     * checked when leaving the field and by {@link #checkDates}. An unchanged value is always accepted (e.g. an
     * unusual date from an imported file), a disabled field too.
     */
    static VBox dateCell(TextField field, String originalDate) {
        return dateCell(field, () -> originalDate);
    }

    /** Like {@link #dateCell(TextField, String)} for a field that is used for several dates one after the other. */
    public static VBox dateCell(TextField field, Supplier<String> originalDate) {
        Label hint = Styles.label("", Styles.CONFLICT_TEXT);
        hint.setWrapText(true);
        showHint(hint, false);
        Styles.style(field, "date-input");
        BooleanSupplier check = () -> {
            String problem = null;
            if (!field.isDisabled() && !field.getText().equals(GedcomDateFormatter.format(originalDate.get()))) {
                if (!GedcomDateFormatter.isValidInput(field.getText())) {
                    problem = "personEdit.invalidDate";
                } else if (GedcomDateFormatter.isInFuture(field.getText(), LocalDate.now())) {
                    problem = "personEdit.futureDate";
                }
            }
            if (problem != null) {
                hint.setText(Texts.get(problem));
            }
            showHint(hint, problem != null);
            return problem == null;
        };
        field.getProperties().put(DATE_CHECK, check);
        field.textProperty().addListener((obs, old, text) -> showHint(hint, false));
        field.focusedProperty().addListener((obs, old, focused) -> {
            if (!focused) {
                check.getAsBoolean();
            }
        });
        return new VBox(2, field, hint);
    }

    /** Checks one date field and shows its hint if needed. @return {@code true} if it fits */
    public static boolean checkDate(TextField field) {
        return !(field.getProperties().get(DATE_CHECK) instanceof BooleanSupplier c) || c.getAsBoolean();
    }

    /** Checks every date field below {@code root}; focuses the first wrong one. @return {@code true} if all fit */
    static boolean checkDates(Node root) {
        TextField first = null;
        for (Node node : root.lookupAll(".date-input")) {
            if (node instanceof TextField field && shown(field)
                    && field.getProperties().get(DATE_CHECK) instanceof BooleanSupplier c
                    && !c.getAsBoolean() && first == null) {
                first = field;
            }
        }
        if (first != null) {
            first.requestFocus();
        }
        return first == null;
    }

    /** Whether the node and all its parents are visible (a hidden part of the form is not checked). */
    private static boolean shown(Node node) {
        for (Node n = node; n != null; n = n.getParent()) {
            if (!n.isVisible()) {
                return false;
            }
        }
        return true;
    }

    private static void showHint(Label hint, boolean show) {
        hint.setVisible(show);
        hint.setManaged(show);
    }

    static String nullToEmpty(String value) {
        return value == null ? "" : value;
    }

    static String emptyToNull(String value) {
        return value == null || value.isBlank() ? null : value.trim();
    }
}
