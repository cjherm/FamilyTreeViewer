package de.familytreeviewer.ui;

import de.familytreeviewer.AppSettings;
import de.familytreeviewer.model.ChronikImage;
import de.familytreeviewer.model.Activity;
import de.familytreeviewer.model.Event;
import de.familytreeviewer.model.Family;
import de.familytreeviewer.model.MediaType;
import de.familytreeviewer.model.Person;
import de.familytreeviewer.model.PersonData;
import de.familytreeviewer.model.Portrait;
import de.familytreeviewer.model.Sex;
import javafx.event.ActionEvent;
import javafx.geometry.Insets;
import javafx.geometry.VPos;
import javafx.scene.Cursor;
import javafx.scene.Node;
import javafx.scene.control.Alert;
import javafx.scene.control.Button;
import javafx.scene.control.ButtonType;
import javafx.scene.control.CheckBox;
import javafx.scene.control.ChoiceBox;
import javafx.scene.control.ComboBox;
import javafx.scene.control.Dialog;
import javafx.scene.control.Label;
import javafx.scene.control.ScrollPane;
import javafx.scene.control.TextArea;
import javafx.scene.control.TextField;
import javafx.scene.control.Tooltip;
import javafx.scene.layout.ColumnConstraints;
import javafx.scene.layout.GridPane;
import javafx.scene.layout.HBox;
import javafx.scene.layout.Priority;
import javafx.scene.layout.StackPane;
import javafx.scene.layout.VBox;
import javafx.stage.Window;
import javafx.util.StringConverter;

import java.io.File;
import java.util.ArrayList;
import java.util.List;
import java.util.Optional;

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
     * @param portrait  geändertes Porträt, oder {@code null}, wenn es unverändert bleibt
     */
    public record Result(PersonData data, List<File> newImages, PortraitChange portrait) {
    }

    /**
     * Ein im Dialog gewähltes Porträt; wird erst mit „OK“ übernommen.
     *
     * @param portrait das neue Porträt, oder {@code null} zum Entfernen
     * @param newImage Bild von der Festplatte (schon in die Arbeitskopie kopiert), das dafür
     *                 zur Chronik hinzugefügt werden muss, oder {@code null}
     */
    public record PortraitChange(Portrait portrait, ChronikImage newImage) {
    }

    /** Vorschau und Auswahl des Porträts. */
    public interface PortraitSupport {
        /** Vorschau des Porträts in der angegebenen Höhe; bei {@code change == null} das gespeicherte Porträt. */
        Node preview(PortraitChange change, double height);

        /**
         * Lässt ein Porträt wählen und zuschneiden.
         *
         * @param current die bisherige Auswahl im Dialog, oder {@code null}
         * @return die neue Auswahl, oder leer bei Abbruch
         */
        Optional<PortraitChange> choose(Window owner, PortraitChange current);
    }

    /** Höhe des Porträts (etwa drei Zeilen); Breite im Passbild-Format. */
    private static final double PORTRAIT_HEIGHT = 100;

    private final PortraitSupport portraits;
    private final StackPane portraitHolder = new StackPane();
    private PortraitChange portraitChange;

    private final List<File> newImages = new ArrayList<>();
    private final Label newImagesLabel = new Label();

    private final TextField givenName = new TextField();
    private final TextField surname = new TextField();
    private final TextField birthSurname = new TextField();
    private final ChoiceBox<Sex> sex = new ChoiceBox<>();
    private final TextField birthDate = new TextField();
    private final PlaceField birthPlace;
    private final CheckBox deceased = new CheckBox("verstorben");
    private final TextField deathDate = new TextField();
    private final PlaceField deathPlace;
    private final EventFields baptism;
    private final EventFields firstCommunion;
    private final EventFields confirmation;
    private final List<PartnershipFields> partnerships = new ArrayList<>();
    private final ActivityList education = new ActivityList(List.of("Kindergarten/Kita", "Grundschule",
            "Hauptschule", "Realschule", "Sekundarschule", "Gesamtschule", "Gymnasium", "Berufsschule",
            "Ausbildung", "Technikum", "Fachhochschule", "Studium", "Promotion"),
            "Art", "Einrichtung, z. B. Goethe-Gymnasium");
    private final ActivityList occupations = new ActivityList(List.of(),
            "Beruf, z. B. Schreiner", "Arbeitgeber, z. B. Firma Bosch");
    private final NameDayField nameDay;
    private final CheckBox noChildren = new CheckBox("Hat keine Kinder");
    private final CheckBox noSiblings = new CheckBox("Hat keine Geschwister");
    private final VBox notesBox = new VBox(8);
    private final List<TextArea> noteAreas = new ArrayList<>();
    private final PersonData original;

    /**
     * @param imageCount Anzahl der Bilder, mit denen die Person bereits verknüpft ist
     * @param portraits  Vorschau und Auswahl des Porträts
     */
    public PersonEditDialog(Window owner, Person person, int imageCount, PortraitSupport portraits) {
        this.portraits = portraits;
        initOwner(owner);
        setTitle("Person bearbeiten");
        setHeaderText(person.getFullName());
        setResizable(true);

        PersonData data = PersonData.of(person);
        this.original = data;
        givenName.setText(data.givenName());
        surname.setText(data.surname());
        birthSurname.setText(nullToEmpty(data.birthSurname()));
        birthSurname.setPromptText("nur wenn abweichend, z. B. nach der Heirat");
        baptism = new EventFields(data.baptism());
        firstCommunion = new EventFields(data.firstCommunion());
        confirmation = new EventFields(data.confirmation());
        for (Family family : person.getSpouseFamilies()) {
            partnerships.add(new PartnershipFields(family, family.getPartnerOf(person)));
        }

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
        birthPlace = new PlaceField(data.birthPlace());

        deceased.setSelected(data.deceased());
        deathDate.setText(GedcomDateFormatter.format(data.deathDate()));
        deathPlace = new PlaceField(data.deathPlace());
        deathDate.disableProperty().bind(deceased.selectedProperty().not());
        deathPlace.disableProperty().bind(deceased.selectedProperty().not());

        data.education().forEach(education::add);
        data.occupations().forEach(occupations::add);
        nameDay = new NameDayField(data.nameDay(), givenName::getText);
        noChildren.setSelected(data.noChildren());
        noSiblings.setSelected(data.noSiblings());

        data.notes().forEach(this::addNoteArea);
        Button addNote = new Button("Notiz hinzufügen");
        addNote.setOnAction(e -> addNoteArea("").requestFocus());

        birthDate.setPromptText("Datum");
        deathDate.setPromptText("Datum");

        GridPane grid = new GridPane();
        grid.setHgap(12);
        grid.setVgap(10);
        grid.setPadding(new Insets(16));
        // Spalten: Beschriftung | Feld | Feld | Porträt (nur in den ersten vier Zeilen, darunter
        // reichen die Felder bis zum rechten Rand)
        ColumnConstraints portraitColumn = new ColumnConstraints(PortraitView.width(PORTRAIT_HEIGHT));
        grid.getColumnConstraints().addAll(
                new ColumnConstraints(90),
                grow(), grow(), portraitColumn);

        portraitHolder.setCursor(Cursor.HAND);
        portraitHolder.setOnMouseClicked(e -> choosePortrait());
        Tooltip.install(portraitHolder, new Tooltip("Porträt: klicken, um ein vorhandenes Bild der Chronik "
                + "oder ein neues Foto von der Festplatte zu wählen"));
        updatePortrait();
        GridPane.setValignment(portraitHolder, VPos.TOP);
        grid.add(portraitHolder, 3, 0, 1, 4);

        int row = 0;
        grid.add(label("Vorname"), 0, row);
        grid.add(givenName, 1, row++, 2, 1);
        grid.add(label("Nachname"), 0, row);
        grid.add(surname, 1, row++, 2, 1);
        grid.add(label("Geburtsname"), 0, row);
        grid.add(birthSurname, 1, row++, 2, 1);
        grid.add(label("Geschlecht"), 0, row);
        grid.add(sex, 1, row++);
        grid.add(label("Geburt"), 0, row);
        grid.add(birthDate, 1, row);
        grid.add(birthPlace, 2, row++, 2, 1);
        row = baptism.addTo(grid, row, "Taufe");
        row = firstCommunion.addTo(grid, row, "Erstkommunion");
        row = confirmation.addTo(grid, row, "Konfirmation");
        grid.add(label("Tod"), 0, row);
        grid.add(deceased, 1, row++);
        grid.add(deathDate, 1, row);
        grid.add(deathPlace, 2, row++, 2, 1);
        grid.add(Styles.hint("Datum z. B.: 14.03.1920 · März 1920 · 1920 · ca. 1980 · vor 1900 · "
                + "zwischen 1900 und 1910"), 1, row++, 3, 1);
        if (partnerships.isEmpty()) {
            grid.add(label("Partner"), 0, row);
            grid.add(Styles.hint("Keine Partnerschaft erfasst. Partner hinzufügen ist noch nicht möglich."),
                    1, row++, 3, 1);
        }
        for (PartnershipFields partnership : partnerships) {
            row = partnership.addTo(grid, row);
        }
        row = education.addTo(grid, row, "Bildung", "Bildung hinzufügen",
                "Art frei wählbar oder aus der Liste; Zeitraum z. B. „von 1990 bis 1998“, „ab 2015“ oder „bis 1975“.");
        row = occupations.addTo(grid, row, "Beruf", "Beruf hinzufügen",
                "Mehrere Berufe nacheinander möglich; Zeitraum wie bei der Bildung.");
        if (AppSettings.isNameDaysEnabled()) {
            grid.add(label("Namenstag"), 0, row);
            grid.add(nameDay, 1, row++, 3, 1);
        }
        grid.add(label("Familie"), 0, row);
        grid.add(noChildren, 1, row);
        grid.add(noSiblings, 2, row++, 2, 1);
        grid.add(Styles.hint("Ankreuzen, wenn sicher bekannt ist, dass es keine gibt "
                + "(statt „nicht erfasst“)."), 1, row++, 3, 1);
        Button addImages = new Button("Medien hinzufügen …");
        addImages.setOnAction(e -> {
            newImages.addAll(ChronikFileChooser.showMediaDialog(getDialogPane().getScene().getWindow()));
            updateNewImagesLabel(imageCount);
        });
        updateNewImagesLabel(imageCount);
        newImagesLabel.setWrapText(true);
        grid.add(label("Medien"), 0, row);
        grid.add(new VBox(4, addImages, newImagesLabel), 1, row++, 3, 1);
        Label notesLabel = label("Notizen");
        GridPane.setValignment(notesLabel, VPos.TOP);
        grid.add(notesLabel, 0, row);
        grid.add(new VBox(8, notesBox, addNote), 1, row, 3, 1);

        ScrollPane scroll = new ScrollPane(grid);
        scroll.setFitToWidth(true);
        scroll.setPrefViewportHeight(480);
        getDialogPane().setContent(scroll);
        getDialogPane().setPrefWidth(640);
        getDialogPane().getButtonTypes().addAll(ButtonType.OK, ButtonType.CANCEL);

        setOnShown(e -> givenName.requestFocus());
        getDialogPane().lookupButton(ButtonType.OK).addEventFilter(ActionEvent.ACTION, e -> {
            if (AppSettings.isNameDaysEnabled() && !nameDay.isValid()) {
                e.consume();
                Dialogs.ask(getDialogPane().getScene().getWindow(), Alert.AlertType.WARNING, "Namenstag",
                        "Der Namenstag ist ungültig.", "Bitte Tag und Monat eingeben, z. B. 29.06. oder 29. Juni, "
                                + "oder das Feld leeren.", ButtonType.OK);
                nameDay.textField().requestFocus();
            }
        });
        setResultConverter(button -> button == ButtonType.OK
                ? new Result(collect(), List.copyOf(newImages), portraitChange)
                : null);
    }

    private void choosePortrait() {
        portraits.choose(getDialogPane().getScene().getWindow(), portraitChange).ifPresent(change -> {
            portraitChange = change;
            updatePortrait();
        });
    }

    private void updatePortrait() {
        portraitHolder.getChildren().setAll(portraits.preview(portraitChange, PORTRAIT_HEIGHT));
    }

    private PersonData collect() {
        return new PersonData(
                givenName.getText(),
                surname.getText(),
                sex.getValue(),
                date(birthDate, original.birthDate()),
                birthPlace.getValue(),
                deceased.isSelected(),
                date(deathDate, original.deathDate()),
                deathPlace.getValue(),
                original.occupation(), // ersetzt durch die Berufsliste (withOccupations)
                noteAreas.stream().map(TextArea::getText).toList(),
                noChildren.isSelected(),
                noSiblings.isSelected(),
                AppSettings.isNameDaysEnabled() ? nameDay.getValue() : original.nameDay(),
                emptyToNull(birthSurname.getText()),
                baptism.value(),
                firstCommunion.value(),
                confirmation.value(),
                partnerships.stream().map(PartnershipFields::value).toList(),
                education.values(),
                null).withOccupations(occupations.values());
    }

    /** Liste von Bildungsabschnitten bzw. Berufen mit „… hinzufügen“ und ✕ je Eintrag. */
    private static final class ActivityList {
        private final List<String> suggestions;
        private final String namePrompt;
        private final String agencyPrompt;
        private final VBox box = new VBox(10);
        private final List<ActivityFields> entries = new ArrayList<>();

        /** @param suggestions Vorschläge für die Bezeichnung (frei änderbar); leer = einfaches Textfeld */
        ActivityList(List<String> suggestions, String namePrompt, String agencyPrompt) {
            this.suggestions = suggestions;
            this.namePrompt = namePrompt;
            this.agencyPrompt = agencyPrompt;
        }

        ActivityFields add(Activity entry) {
            ActivityFields fields = new ActivityFields(entry, suggestions, namePrompt, agencyPrompt);
            fields.remove.setOnAction(e -> {
                entries.remove(fields);
                box.getChildren().remove(fields.box);
            });
            entries.add(fields);
            box.getChildren().add(fields.box);
            return fields;
        }

        int addTo(GridPane grid, int row, String text, String addText, String hint) {
            Button addButton = new Button(addText);
            addButton.setOnAction(e -> add(null).name.requestFocus());
            Label label = label(text);
            GridPane.setValignment(label, VPos.TOP);
            grid.add(label, 0, row);
            grid.add(new VBox(8, box, addButton, Styles.hint(hint)), 1, row, 3, 1);
            return row + 1;
        }

        List<Activity> values() {
            return entries.stream().map(ActivityFields::value).toList();
        }
    }

    /** Ein Eintrag: Bezeichnung (Art bzw. Beruf), Einrichtung bzw. Arbeitgeber, Zeitraum, Ort. */
    private static final class ActivityFields {
        /** Eingabefeld der Bezeichnung: ein ComboBox-Editor (mit Vorschlägen) oder ein Textfeld. */
        private final TextField name;
        private final TextField agency = new TextField();
        private final TextField date = new TextField();
        private final PlaceField place;
        private final Button remove = new Button("✕");
        private final String originalDate;
        private final VBox box;

        ActivityFields(Activity entry, List<String> suggestions, String namePrompt, String agencyPrompt) {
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
            date.setPromptText("Zeitraum");
            place = new PlaceField(entry == null ? null : entry.place());
            remove.setTooltip(new Tooltip("Eintrag entfernen"));
            originalDate = entry == null ? null : entry.date();
            if (entry != null) {
                name.setText(nullToEmpty(entry.name()));
                agency.setText(nullToEmpty(entry.agency()));
                date.setText(GedcomDateFormatter.format(entry.date()));
            }
            HBox first = new HBox(8, nameNode, agency);
            HBox second = new HBox(8, date, place, remove);
            HBox.setHgrow(agency, Priority.ALWAYS);
            HBox.setHgrow(place, Priority.ALWAYS);
            date.setPrefColumnCount(11);
            box = new VBox(6, first, second);
        }

        Activity value() {
            return new Activity(emptyToNull(name.getText()), emptyToNull(agency.getText()),
                    date(date, originalDate), place.getValue());
        }
    }

    /** Datum und Ort eines Ereignisses (Taufe, Heirat, …). */
    private static final class EventFields {
        private final TextField date = new TextField();
        private final PlaceField place;
        private final String originalDate;

        EventFields(Event event) {
            originalDate = event == null ? null : event.date();
            date.setText(GedcomDateFormatter.format(originalDate));
            place = new PlaceField(event == null ? null : event.place());
            date.setPromptText("Datum");
        }

        int addTo(GridPane grid, int row, String text) {
            grid.add(label(text), 0, row);
            grid.add(date, 1, row);
            grid.add(place, 2, row, 2, 1);
            return row + 1;
        }

        /** Die Eingabe, oder {@code null}, wenn Datum und Ort leer sind. */
        Event value() {
            String d = date(date, originalDate);
            String p = place.getValue();
            return d == null && p == null ? null : new Event(d, p);
        }
    }

    /** Verlobung, Heirat und Scheidung einer Partnerschaft (gelten für beide Partner). */
    private static final class PartnershipFields {
        private final String familyId;
        private final String partnerName;
        private final EventFields engagement;
        private final EventFields marriage;
        private final CheckBox divorced = new CheckBox("geschieden");
        private final EventFields divorce;

        PartnershipFields(Family family, Person partner) {
            PersonData.Partnership data = PersonData.Partnership.of(family);
            familyId = family.getId();
            partnerName = partner == null ? null : partner.getFullName();
            engagement = new EventFields(data.engagement());
            marriage = new EventFields(data.marriage());
            divorce = new EventFields(data.divorce());
            divorced.setSelected(data.divorced());
            divorce.date.disableProperty().bind(divorced.selectedProperty().not());
            divorce.place.disableProperty().bind(divorced.selectedProperty().not());
        }

        int addTo(GridPane grid, int row) {
            Label title = Styles.bold(partnerName == null ? "Partnerschaft (Partner nicht erfasst)"
                    : "Partnerschaft mit " + partnerName);
            grid.add(new VBox(2, title, Styles.hint(partnerName == null ? "Gilt für diese Familie."
                    : "Gilt auch für " + partnerName + ".")), 1, row++, 3, 1);
            row = engagement.addTo(grid, row, "Verlobung");
            row = marriage.addTo(grid, row, "Heirat");
            grid.add(label("Scheidung"), 0, row);
            grid.add(divorced, 1, row++);
            grid.add(divorce.date, 1, row);
            grid.add(divorce.place, 2, row++, 2, 1);
            return row;
        }

        PersonData.Partnership value() {
            boolean isDivorced = divorced.isSelected();
            return new PersonData.Partnership(familyId, engagement.value(), marriage.value(), isDivorced,
                    isDivorced ? divorce.value() : null);
        }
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
        String text = existing == 0 ? "Noch keine Medien verknüpft."
                : Styles.count(existing, "Mediendatei", "Mediendateien") + " verknüpft.";
        if (!newImages.isEmpty()) {
            text += " Neu hinzugefügt (" + newImages.size() + "): "
                    + String.join(", ", newImages.stream().map(File::getName).toList());
            if (newImages.stream().anyMatch(f -> MediaType.of(f.getName()) == MediaType.IMAGE)) {
                text += "\nNach „OK“ können die Personen auf den neuen Bildern markiert werden.";
            }
        }
        newImagesLabel.setText(text);
        Styles.style(newImagesLabel, Styles.SECONDARY);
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
        return Styles.label(text + ":", Styles.SECONDARY);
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
