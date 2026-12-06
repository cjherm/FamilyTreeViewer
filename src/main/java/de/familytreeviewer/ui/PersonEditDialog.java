package de.familytreeviewer.ui;

import de.familytreeviewer.model.Person;
import de.familytreeviewer.model.PersonData;
import de.familytreeviewer.model.Sex;
import javafx.geometry.Insets;
import javafx.geometry.VPos;
import javafx.scene.control.Button;
import javafx.scene.control.ButtonType;
import javafx.scene.control.CheckBox;
import javafx.scene.control.ChoiceBox;
import javafx.scene.control.Dialog;
import javafx.scene.control.Label;
import javafx.scene.control.ScrollPane;
import javafx.scene.control.TextArea;
import javafx.scene.control.TextField;
import javafx.scene.layout.ColumnConstraints;
import javafx.scene.layout.GridPane;
import javafx.scene.layout.Priority;
import javafx.scene.layout.VBox;
import javafx.stage.Window;
import javafx.util.StringConverter;

import java.io.File;
import java.util.ArrayList;
import java.util.List;

/**
 * Dialog zum Bearbeiten aller Angaben einer Person.
 * Liefert die geänderten Angaben, oder nichts bei „Abbrechen“.
 */
public class PersonEditDialog extends Dialog<PersonEditDialog.Result> {

    /**
     * Ergebnis des Dialogs.
     *
     * @param data      die geänderten Angaben
     * @param newImages neu ausgewählte Bilder, die mit der Person verknüpft werden sollen
     */
    public record Result(PersonData data, List<File> newImages) {
    }

    private final List<File> newImages = new ArrayList<>();
    private final Label newImagesLabel = new Label();

    private final TextField givenName = new TextField();
    private final TextField surname = new TextField();
    private final ChoiceBox<Sex> sex = new ChoiceBox<>();
    private final TextField birthDate = new TextField();
    private final TextField birthPlace = new TextField();
    private final CheckBox deceased = new CheckBox("verstorben");
    private final TextField deathDate = new TextField();
    private final TextField deathPlace = new TextField();
    private final TextField occupation = new TextField();
    private final CheckBox noChildren = new CheckBox("Hat keine Kinder");
    private final CheckBox noSiblings = new CheckBox("Hat keine Geschwister");
    private final VBox notesBox = new VBox(8);
    private final List<TextArea> noteAreas = new ArrayList<>();
    private final PersonData original;

    /** @param imageCount Anzahl der Bilder, mit denen die Person bereits verknüpft ist */
    public PersonEditDialog(Window owner, Person person, int imageCount) {
        initOwner(owner);
        setTitle("Person bearbeiten");
        setHeaderText(person.getFullName());
        setResizable(true);

        PersonData data = PersonData.of(person);
        this.original = data;
        givenName.setText(data.givenName());
        surname.setText(data.surname());

        sex.getItems().setAll(Sex.values());
        sex.setConverter(new StringConverter<>() {
            @Override
            public String toString(Sex value) {
                return value == null ? "" : PersonFormat.sex(value);
            }

            @Override
            public Sex fromString(String string) {
                return null;
            }
        });
        sex.setValue(data.sex());

        birthDate.setText(GedcomDateFormatter.format(data.birthDate()));
        birthPlace.setText(nullToEmpty(data.birthPlace()));

        deceased.setSelected(data.deceased());
        deathDate.setText(GedcomDateFormatter.format(data.deathDate()));
        deathPlace.setText(nullToEmpty(data.deathPlace()));
        deathDate.disableProperty().bind(deceased.selectedProperty().not());
        deathPlace.disableProperty().bind(deceased.selectedProperty().not());

        occupation.setText(nullToEmpty(data.occupation()));
        noChildren.setSelected(data.noChildren());
        noSiblings.setSelected(data.noSiblings());

        data.notes().forEach(this::addNoteArea);
        Button addNote = new Button("Notiz hinzufügen");
        addNote.setOnAction(e -> addNoteArea("").requestFocus());

        birthDate.setPromptText("Datum");
        birthPlace.setPromptText("Ort");
        deathDate.setPromptText("Datum");
        deathPlace.setPromptText("Ort");

        GridPane grid = new GridPane();
        grid.setHgap(12);
        grid.setVgap(10);
        grid.setPadding(new Insets(16));
        grid.getColumnConstraints().addAll(
                new ColumnConstraints(90),
                grow(), grow());

        int row = 0;
        grid.add(label("Vorname"), 0, row);
        grid.add(givenName, 1, row++, 2, 1);
        grid.add(label("Nachname"), 0, row);
        grid.add(surname, 1, row++, 2, 1);
        grid.add(label("Geschlecht"), 0, row);
        grid.add(sex, 1, row++);
        grid.add(label("Geburt"), 0, row);
        grid.add(birthDate, 1, row);
        grid.add(birthPlace, 2, row++);
        grid.add(label("Tod"), 0, row);
        grid.add(deceased, 1, row++);
        grid.add(deathDate, 1, row);
        grid.add(deathPlace, 2, row++);
        Label hint = new Label("Datum z. B.: 14.03.1920 · März 1920 · 1920 · ca. 1980 · vor 1900 · zwischen 1900 und 1910");
        hint.setStyle("-fx-text-fill: #888; -fx-font-size: 11px;");
        hint.setWrapText(true);
        grid.add(hint, 1, row++, 2, 1);
        grid.add(label("Beruf"), 0, row);
        grid.add(occupation, 1, row++, 2, 1);
        grid.add(label("Familie"), 0, row);
        grid.add(noChildren, 1, row);
        grid.add(noSiblings, 2, row++);
        Label familyHint = new Label("Ankreuzen, wenn sicher bekannt ist, dass es keine gibt "
                + "(statt „nicht erfasst“).");
        familyHint.setStyle("-fx-text-fill: #888; -fx-font-size: 11px;");
        familyHint.setWrapText(true);
        grid.add(familyHint, 1, row++, 2, 1);
        Button addImages = new Button("Bild/er hinzufügen …");
        addImages.setOnAction(e -> {
            newImages.addAll(ChronikFileChooser.showImagesDialog(getDialogPane().getScene().getWindow()));
            updateNewImagesLabel(imageCount);
        });
        updateNewImagesLabel(imageCount);
        newImagesLabel.setWrapText(true);
        grid.add(label("Bilder"), 0, row);
        grid.add(new VBox(4, addImages, newImagesLabel), 1, row++, 2, 1);
        Label notesLabel = label("Notizen");
        GridPane.setValignment(notesLabel, VPos.TOP);
        grid.add(notesLabel, 0, row);
        grid.add(new VBox(8, notesBox, addNote), 1, row, 2, 1);

        ScrollPane scroll = new ScrollPane(grid);
        scroll.setFitToWidth(true);
        scroll.setPrefViewportHeight(480);
        getDialogPane().setContent(scroll);
        getDialogPane().setPrefWidth(640);
        getDialogPane().getButtonTypes().addAll(ButtonType.OK, ButtonType.CANCEL);

        setOnShown(e -> givenName.requestFocus());
        setResultConverter(button -> button == ButtonType.OK ? new Result(collect(), List.copyOf(newImages)) : null);
    }

    private PersonData collect() {
        return new PersonData(
                givenName.getText(),
                surname.getText(),
                sex.getValue(),
                date(birthDate, original.birthDate()),
                emptyToNull(birthPlace.getText()),
                deceased.isSelected(),
                date(deathDate, original.deathDate()),
                emptyToNull(deathPlace.getText()),
                emptyToNull(occupation.getText()),
                noteAreas.stream().map(TextArea::getText).toList(),
                noChildren.isSelected(),
                noSiblings.isSelected());
    }

    /**
     * Wandelt die Eingabe ins GEDCOM-Format. Wurde das Feld nicht verändert, bleibt die
     * ursprüngliche Angabe exakt erhalten (auch bei Formaten, die die Anzeige vereinfacht).
     */
    private static String date(TextField field, String originalDate) {
        if (field.getText().equals(GedcomDateFormatter.format(originalDate))) {
            return originalDate;
        }
        return GedcomDateFormatter.toGedcom(field.getText());
    }

    private void updateNewImagesLabel(int existing) {
        String text = existing == 0 ? "Noch keine Bilder verknüpft."
                : existing == 1 ? "1 Bild verknüpft." : existing + " Bilder verknüpft.";
        if (!newImages.isEmpty()) {
            text += " Neu hinzugefügt (" + newImages.size() + "): "
                    + String.join(", ", newImages.stream().map(File::getName).toList())
                    + "\nNach „OK“ können die Personen im Bild markiert werden.";
        }
        newImagesLabel.setText(text);
        newImagesLabel.setStyle("-fx-text-fill: #666;");
    }

    private TextArea addNoteArea(String text) {
        TextArea area = new TextArea(text);
        area.setWrapText(true);
        area.setPrefRowCount(3);
        area.setPromptText("Leere Notizen werden gelöscht.");
        noteAreas.add(area);
        notesBox.getChildren().add(area);
        return area;
    }

    private static Label label(String text) {
        Label label = new Label(text + ":");
        label.setStyle("-fx-text-fill: #666;");
        return label;
    }

    private static ColumnConstraints grow() {
        ColumnConstraints c = new ColumnConstraints();
        c.setHgrow(Priority.ALWAYS);
        return c;
    }

    private static String nullToEmpty(String value) {
        return value == null ? "" : value;
    }

    private static String emptyToNull(String value) {
        return value == null || value.isBlank() ? null : value.trim();
    }
}
