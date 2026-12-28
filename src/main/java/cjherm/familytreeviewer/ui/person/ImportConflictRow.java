package cjherm.familytreeviewer.ui.person;

import cjherm.familytreeviewer.model.GedcomDate;
import cjherm.familytreeviewer.model.ImportComparison.Difference;
import cjherm.familytreeviewer.model.ImportComparison.Fact;
import cjherm.familytreeviewer.model.ImportComparison.Part;
import cjherm.familytreeviewer.model.ImportComparison.Resolution;
import cjherm.familytreeviewer.model.Sex;
import cjherm.familytreeviewer.texts.Texts;
import cjherm.familytreeviewer.ui.common.Styles;
import cjherm.familytreeviewer.ui.format.GedcomDateFormatter;
import cjherm.familytreeviewer.ui.format.PersonFormat;
import javafx.geometry.Insets;
import javafx.geometry.Pos;
import javafx.geometry.VPos;
import javafx.scene.control.Label;
import javafx.scene.control.RadioButton;
import javafx.scene.control.TextField;
import javafx.scene.control.ToggleGroup;
import javafx.scene.layout.GridPane;
import javafx.scene.layout.HBox;
import javafx.scene.layout.Priority;
import javafx.scene.layout.Region;
import javafx.scene.layout.VBox;

import java.time.LocalDate;
import java.time.MonthDay;
import java.util.List;

/**
 * One contradiction in the {@link ImportConflictDialog}: the own value, the imported one, "Alternative" with an input
 * (not for sex and parents, which cannot be typed in), and "None".
 */
final class ImportConflictRow {

    private final Difference difference;
    private final ToggleGroup group = new ToggleGroup();
    private final RadioButton own;
    private final RadioButton imported;
    private final RadioButton none = choice(Texts.get("importConflict.none"));
    private final RadioButton other = choice(Texts.get("importConflict.other"));
    /** The input for "Alternative": given name and surname, or a single value. */
    private final List<TextField> fields;
    private final Label hint = Styles.label("", Styles.CONFLICT_TEXT);

    ImportConflictRow(Difference difference) {
        this.difference = difference;
        own = choice(value(difference, difference.own()));
        imported = choice(value(difference, difference.other()));
        own.setSelected(true);
        fields = difference.fact() == Fact.NAME
                ? List.of(field("personEdit.givenName"), field("personEdit.surname")) : List.of(field(null));
        other.setMinWidth(RadioButton.USE_PREF_SIZE);
        other.setOnAction(e -> fields.get(0).requestFocus());
        hint.setWrapText(true);
        hint.setMinHeight(Label.USE_PREF_SIZE);
        showHint(null);
        group.selectedToggleProperty().addListener((o, old, now) -> showHint(null));
    }

    private RadioButton choice(String text) {
        RadioButton button = new RadioButton(text);
        button.setToggleGroup(group);
        button.setWrapText(true);
        button.setMinHeight(RadioButton.USE_PREF_SIZE);
        GridPane.setValignment(button, VPos.TOP);
        return button;
    }

    private TextField field(String promptKey) {
        TextField field = new TextField();
        if (promptKey != null) {
            field.setPromptText(Texts.get(promptKey));
        }
        field.setPrefColumnCount(10);
        field.textProperty().addListener((o, old, text) -> {
            other.setSelected(true);
            showHint(null);
        });
        return field;
    }

    /** Adds the choices from the line {@code row} on; @return the next free line. */
    int addTo(GridPane grid, int row) {
        Label fact = new Label(label(difference));
        fact.setWrapText(true);
        GridPane.setValignment(fact, VPos.TOP);
        grid.addRow(row, fact, own, imported);
        for (Region part : List.of(fact, own, imported)) {
            GridPane.setMargin(part, new Insets(row > 1 ? 10 : 0, 0, 0, 0)); // sets the conflicts apart
        }
        if (difference.fact() == Fact.SEX || difference.fact() == Fact.PARENTS) {
            grid.add(none, 1, row + 1);
        } else {
            VBox inputs = new VBox(4);
            inputs.getChildren().addAll(fields);
            inputs.getChildren().add(hint);
            HBox.setHgrow(inputs, Priority.ALWAYS);
            HBox entry = new HBox(6, other, inputs);
            entry.setAlignment(Pos.TOP_LEFT);
            grid.add(entry, 1, row + 1);
            grid.add(none, 2, row + 1);
        }
        return row + 2;
    }

    void chooseOwn() {
        own.setSelected(true);
    }

    void chooseImported() {
        imported.setSelected(true);
    }

    void focus() {
        fields.get(0).requestFocus();
    }

    /** Whether the entered value can be used; otherwise the hint says why not. */
    boolean check() {
        String problem = other.isSelected() ? problem() : null;
        showHint(problem);
        return problem == null;
    }

    private String problem() {
        if (fields.stream().allMatch(f -> f.getText().isBlank())) {
            return "importConflict.enterValue";
        }
        String text = fields.get(0).getText();
        if (difference.part() == Part.DATE) {
            return !GedcomDateFormatter.isValidInput(text) ? "personEdit.invalidDate"
                    : GedcomDateFormatter.isInFuture(text, LocalDate.now()) ? "personEdit.futureDate" : null;
        }
        return difference.fact() == Fact.NAME_DAY && NameDayField.parse(text) == null
                ? "personEdit.invalidNameDay" : null;
    }

    private void showHint(String key) {
        hint.setText(key == null ? "" : Texts.get(key));
        hint.setVisible(key != null);
        hint.setManaged(key != null);
    }

    /** The decision, or {@code null} if the own value stays. */
    Resolution resolution() {
        return imported.isSelected() ? Resolution.imported(difference)
                : none.isSelected() ? Resolution.none(difference)
                : other.isSelected() ? Resolution.other(difference, entered()) : null;
    }

    /** The entered value in GEDCOM format. */
    private String entered() {
        String text = fields.get(0).getText().trim();
        if (difference.part() == Part.DATE) {
            return GedcomDateFormatter.toGedcom(text);
        }
        return switch (difference.fact()) {
            case NAME_DAY -> GedcomDate.formatDayMonth(NameDayField.parse(text));
            case NAME -> (text.replace("/", "") + " /" + fields.get(1).getText().trim().replace("/", "") + "/").trim();
            case BIRTH_NAME -> text.replace("/", "");
            default -> text;
        };
    }

    /** E.g. "Birth (place)" or "Marriage with Anna Schmidt (date)". */
    private static String label(Difference d) {
        String fact = Texts.get(switch (d.fact()) {
            case NAME -> "importConflict.name";
            case BIRTH_NAME -> "personEdit.birthName";
            case SEX -> "personView.sex";
            case NAME_DAY -> "personView.nameDay";
            case BIRTH -> "event.birth";
            case BAPTISM -> "event.baptism";
            case FIRST_COMMUNION -> "event.firstCommunion";
            case CONFIRMATION -> "event.confirmation";
            case DEATH -> "event.death";
            case ENGAGEMENT -> "event.engagement";
            case MARRIAGE -> "event.marriage";
            case DIVORCE -> "event.divorce";
            case PARENTS -> "personView.parents";
        });
        if (d.partner() != null && !d.partner().isBlank()) {
            fact = Texts.get("importConflict.withPartner", fact, d.partner());
        }
        return d.part() == Part.DATE ? Texts.get("importConflict.date", fact)
                : d.part() == Part.PLACE ? Texts.get("importConflict.place", fact) : fact;
    }

    private static String value(Difference d, String raw) {
        if (d.part() == Part.DATE) {
            return GedcomDateFormatter.format(raw);
        }
        if (d.fact() == Fact.SEX) {
            return PersonFormat.sex(Sex.valueOf(raw));
        }
        if (d.fact() == Fact.NAME_DAY) {
            MonthDay day = GedcomDate.parseDayMonth(raw);
            return day == null ? raw : NameDayField.longText(day);
        }
        return raw;
    }
}
