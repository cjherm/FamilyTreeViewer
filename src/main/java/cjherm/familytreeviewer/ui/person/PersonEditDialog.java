package cjherm.familytreeviewer.ui.person;

import cjherm.familytreeviewer.model.Family;
import cjherm.familytreeviewer.model.FamilyLinks;
import cjherm.familytreeviewer.model.NameSuggestions;
import cjherm.familytreeviewer.model.MediaItem;
import cjherm.familytreeviewer.model.NameDays;
import cjherm.familytreeviewer.model.Person;
import cjherm.familytreeviewer.model.PersonData;
import cjherm.familytreeviewer.model.MediaType;
import cjherm.familytreeviewer.model.Portrait;
import cjherm.familytreeviewer.model.Sex;
import cjherm.familytreeviewer.model.PlaceSuggestions;
import cjherm.familytreeviewer.texts.Texts;
import cjherm.familytreeviewer.ui.common.Dialogs;
import cjherm.familytreeviewer.ui.common.FormHistory;
import cjherm.familytreeviewer.ui.common.PlaceField;
import cjherm.familytreeviewer.ui.common.Styles;
import cjherm.familytreeviewer.ui.common.SuggestionField;
import cjherm.familytreeviewer.ui.format.GedcomDateFormatter;
import cjherm.familytreeviewer.ui.format.PersonFormat;
import cjherm.familytreeviewer.ui.help.Help;
import cjherm.familytreeviewer.ui.person.PortraitView;
import javafx.event.ActionEvent;
import javafx.geometry.Insets;
import javafx.geometry.VPos;
import javafx.scene.Cursor;
import javafx.scene.Node;
import javafx.scene.control.Alert;
import javafx.scene.control.ButtonBar;
import javafx.scene.control.ButtonType;
import javafx.scene.control.CheckBox;
import javafx.scene.control.ChoiceBox;
import javafx.scene.control.Dialog;
import javafx.scene.control.Label;
import javafx.scene.control.ScrollPane;
import javafx.scene.control.TextField;
import javafx.scene.control.Tooltip;
import javafx.scene.layout.ColumnConstraints;
import javafx.scene.layout.GridPane;
import javafx.scene.layout.Priority;
import javafx.scene.layout.StackPane;
import javafx.stage.Window;
import javafx.util.StringConverter;

import java.io.File;
import java.util.ArrayList;
import java.util.Collection;
import java.util.HashMap;
import java.util.List;
import java.util.Map;
import java.util.Optional;
import java.util.function.Consumer;

import static cjherm.familytreeviewer.ui.person.EditFields.date;
import static cjherm.familytreeviewer.ui.person.EditFields.emptyToNull;
import static cjherm.familytreeviewer.ui.person.EditFields.label;
import static cjherm.familytreeviewer.ui.person.EditFields.nullToEmpty;

/**
 * Dialog for editing all data of a person.
 * Returns the changed data, or nothing on "Cancel".
 */
public class PersonEditDialog extends Dialog<PersonEditDialog.Result> {

    /**
     * Result of the dialog.
     *
     * @param data      the changed data
     * @param newImages newly chosen images to be linked to the person
     * @param portrait  changed portrait, or {@code null} if it stays unchanged
     * @param links     changes to the family links (may be empty)
     */
    public record Result(PersonData data, List<File> newImages, PortraitChange portrait, FamilyLinks links) {
    }

    /**
     * A portrait chosen in the dialog; only applied on "OK".
     *
     * @param portrait the new portrait, or {@code null} to remove it
     * @param newImage image from disk (already copied into the working copy) that has to be
     *                 added to the chronicle for it, or {@code null}
     * @param source   the file {@code newImage} was copied from, or {@code null}; if it is one of the files added in
     *                 the same dialog, it is not added a second time
     */
    public record PortraitChange(Portrait portrait, MediaItem newImage, File source) {
        public PortraitChange(Portrait portrait, MediaItem newImage) {
            this(portrait, newImage, null);
        }
    }

    /** Preview and choice of the portrait. */
    public interface PortraitSupport {
        /** Preview of the portrait at the given height; for {@code change == null} the stored portrait. */
        Node preview(PortraitChange change, double height);

        /**
         * Lets the user choose and crop a portrait.
         *
         * @param current the previous choice in the dialog, or {@code null}
         * @param added   images added in the same dialog and not yet copied (offered as sources too)
         * @return the new choice, or empty on cancel
         */
        Optional<PortraitChange> choose(Window owner, PortraitChange current, List<File> added);
    }

    /** Height of the portrait (about three rows); width in passport format. */
    private static final double PORTRAIT_HEIGHT = 100;

    private final PortraitSupport portraits;
    private final StackPane portraitHolder = new StackPane();
    private PortraitChange portraitChange;

    private final NewMediaField newMedia;

    private final TextField givenName = new TextField();
    private final SuggestionField<String> surname;
    private final SuggestionField<String> birthSurname;
    private final FamilyFields family;
    private final FormHistory<State> history;
    private final ChoiceBox<Sex> sex = new ChoiceBox<>();
    private final TextField birthDate = new TextField();
    private final PlaceField birthPlace;
    private final CheckBox deceased = new CheckBox(Texts.get("personEdit.deceased"));
    private final TextField deathDate = new TextField();
    private final PlaceField deathPlace;
    private final EventFields baptism;
    private final EventFields firstCommunion;
    private final EventFields confirmation;
    private final List<PartnershipFields> partnerships = new ArrayList<>();
    private final ActivityList education;
    private final ActivityList occupations;
    /** {@code null} while name days are switched off in the settings. */
    private final NameDayField nameDay;
    /** Shown below the name day when "Apply" finds it invalid; hidden again as soon as it is changed. */
    private final Label nameDayError = Styles.label(Texts.get("personEdit.invalidNameDay"), Styles.CONFLICT_TEXT);
    private final CheckBox noChildren = new CheckBox(Texts.get("conflict.flag.children"));
    private final CheckBox noSiblings = new CheckBox(Texts.get("conflict.flag.siblings"));
    private final NotesField notes;
    /** {@code null} while the text about the life is switched off in the settings. */
    private final LifeTextField lifeText;
    private final PersonData original;
    private final String personId;

    /**
     * @param imageCount number of images the person is already linked to
     * @param portraits  preview and choice of the portrait
     * @param nameDays   the name day calendar from the settings, or {@code null} while name days are switched off
     *                   (then the field is not shown and the stored name day stays)
     * @param allPersons all persons of the chronicle: their surnames are suggested for surname and birth surname,
     *                   the persons themselves for family members
     * @param places     places to suggest
     * @param withLifeText whether the text about the life is shown on the person page; otherwise the field is left
     *                   out and a stored text stays
     */
    public PersonEditDialog(Window owner, Person person, int imageCount, PortraitSupport portraits,
                            NameDays.Calendar nameDays, Collection<Person> allPersons, PlaceSuggestions places,
                            boolean withLifeText) {
        education = new ActivityList(List.of(Texts.get("personEdit.educationTypes").split(",")),
                Texts.get("personEdit.educationType"), Texts.get("personEdit.institution"), places);
        occupations = new ActivityList(List.of(),
                Texts.get("personEdit.jobTitle"), Texts.get("personEdit.employer"), places);
        this.portraits = portraits;
        this.personId = person.getId();
        List<String> surnames = NameSuggestions.surnames(allPersons);
        surname = SuggestionField.ofText(typed -> NameSuggestions.matching(surnames, typed));
        birthSurname = SuggestionField.ofText(typed -> NameSuggestions.matching(surnames, typed));
        noChildren.setSelected(person.hasNoChildrenFlag());
        noSiblings.setSelected(person.hasNoSiblingsFlag());
        family = new FamilyFields(person, allPersons, noChildren, noSiblings, places);
        initOwner(owner);
        setTitle(Texts.get("personEdit.title"));
        setHeaderText(PersonFormat.fullName(person));
        setResizable(true);

        PersonData data = PersonData.of(person);
        this.original = data;
        givenName.setText(data.givenName());
        surname.setText(data.surname());
        birthSurname.setText(nullToEmpty(data.birthSurname()));
        birthSurname.setPromptText(Texts.get("personEdit.birthNamePrompt"));
        baptism = new EventFields(data.baptism(), places);
        firstCommunion = new EventFields(data.firstCommunion(), places);
        confirmation = new EventFields(data.confirmation(), places);
        for (Family family : person.getSpouseFamilies()) {
            partnerships.add(new PartnershipFields(family, family.getPartnerOf(person), places));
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
        birthPlace = new PlaceField(data.birthPlace(), places);

        deceased.setSelected(data.deceased());
        deathDate.setText(GedcomDateFormatter.format(data.deathDate()));
        deathPlace = new PlaceField(data.deathPlace(), places);
        deathDate.disableProperty().bind(deceased.selectedProperty().not());
        deathPlace.disableProperty().bind(deceased.selectedProperty().not());

        data.education().forEach(education::add);
        data.occupations().forEach(occupations::add);
        nameDay = nameDays == null ? null : new NameDayField(data.nameDay(), nameDays, givenName::getText);
        noChildren.setSelected(data.noChildren());
        noSiblings.setSelected(data.noSiblings());

        notes = new NotesField(data.notes());
        lifeText = withLifeText ? new LifeTextField(person) : null;
        newMedia = new NewMediaField(imageCount, () -> getDialogPane().getScene().getWindow());

        birthDate.setPromptText(Texts.get("personEdit.date"));
        deathDate.setPromptText(Texts.get("personEdit.date"));

        GridPane grid = new GridPane();
        grid.setHgap(12);
        grid.setVgap(10);
        grid.setPadding(new Insets(16));
        // columns: label | field | field | portrait (only in the first four rows; below that
        // the fields reach the right edge)
        ColumnConstraints portraitColumn = new ColumnConstraints(PortraitView.width(PORTRAIT_HEIGHT));
        grid.getColumnConstraints().addAll(
                new ColumnConstraints(90),
                grow(), grow(), portraitColumn);

        portraitHolder.setCursor(Cursor.HAND);
        portraitHolder.setOnMouseClicked(e -> choosePortrait());
        Tooltip.install(portraitHolder, new Tooltip(Texts.get("personEdit.portraitTooltip")));
        updatePortrait();
        GridPane.setValignment(portraitHolder, VPos.TOP);
        grid.add(portraitHolder, 3, 0, 1, 4);

        int row = 0;
        grid.add(label(Texts.get("personEdit.givenName")), 0, row);
        grid.add(givenName, 1, row++, 2, 1);
        grid.add(label(Texts.get("personEdit.surname")), 0, row);
        grid.add(surname, 1, row++, 2, 1);
        grid.add(label(Texts.get("personEdit.birthName")), 0, row);
        grid.add(birthSurname, 1, row++, 2, 1);
        grid.add(label(Texts.get("personView.sex")), 0, row);
        grid.add(sex, 1, row++);
        grid.add(label(Texts.get("event.birth")), 0, row);
        grid.add(EditFields.dateCell(birthDate, original.birthDate()), 1, row);
        Help.onRows(grid, 0, row, "edit-names");
        Help.on(portraitHolder, "edit-portrait"); // lies in the same rows
        int events = row;
        grid.add(birthPlace, 2, row++, 2, 1);
        row = baptism.addTo(grid, row, Texts.get("event.baptism"));
        row = firstCommunion.addTo(grid, row, Texts.get("event.firstCommunion"));
        row = confirmation.addTo(grid, row, Texts.get("event.confirmation"));
        grid.add(label(Texts.get("event.death")), 0, row);
        grid.add(deceased, 1, row++);
        grid.add(EditFields.dateCell(deathDate, original.deathDate()), 1, row);
        grid.add(deathPlace, 2, row++, 2, 1);
        grid.add(Styles.hint(Texts.get("personEdit.dateHint")), 1, row++, 3, 1);
        Help.onRows(grid, events, row, "edit-events");
        int relatives = row;
        row = family.addTo(grid, row);
        Help.onRows(grid, relatives, row, "edit-family");
        // each partnership in a grid of its own with the same columns, so it can be hidden as a whole when its
        // partner is removed in the dialog
        Map<PartnershipFields, GridPane> partnershipGrids = new HashMap<>();
        for (PartnershipFields partnership : partnerships) {
            GridPane sub = new GridPane();
            sub.setHgap(grid.getHgap());
            sub.setVgap(grid.getVgap());
            sub.getColumnConstraints().addAll(new ColumnConstraints(90), grow(), grow(),
                    new ColumnConstraints(PortraitView.width(PORTRAIT_HEIGHT)));
            partnership.addTo(sub, 0);
            partnershipGrids.put(partnership, sub);
            Help.on(sub, "edit-partnership");
            grid.add(sub, 0, row++, 4, 1);
        }
        family.setOnLinksChanged(() -> partnershipGrids.forEach((partnership, sub) -> {
            boolean shown = partnership.partner() == null || family.keeps(partnership.partner());
            sub.setVisible(shown);
            sub.setManaged(shown);
        }));
        int activities = row;
        row = education.addTo(grid, row, Texts.get("personView.education"), Texts.get("personEdit.addEducation"),
                Texts.get("personEdit.educationHint"));
        row = occupations.addTo(grid, row, Texts.get("personView.occupation"), Texts.get("personEdit.addOccupation"),
                Texts.get("personEdit.occupationHint"));
        Help.onRows(grid, activities, row, "edit-activities");
        if (nameDay != null) {
            int nameDayRow = row;
            grid.add(label(Texts.get("personView.nameDay")), 0, row);
            grid.add(nameDay, 1, row++, 3, 1);
            nameDayError.setWrapText(true);
            nameDayError.setVisible(false);
            nameDayError.setManaged(false);
            nameDay.textField().textProperty().addListener((obs, old, now) -> {
                nameDayError.setVisible(false);
                nameDayError.setManaged(false);
            });
            grid.add(nameDayError, 1, row++, 3, 1);
            Help.onRows(grid, nameDayRow, row, "edit-name-day");
        }
        if (lifeText != null) {
            Label lifeTextLabel = label(Texts.get("personEdit.lifeText"));
            lifeTextLabel.setWrapText(true);
            GridPane.setValignment(lifeTextLabel, VPos.TOP);
            grid.add(lifeTextLabel, 0, row);
            grid.add(lifeText, 1, row, 3, 1);
            Help.onRows(grid, row, row + 1, "edit-life-text");
            row++;
        }
        int mediaRow = row;
        grid.add(label(Texts.get("page.media")), 0, row);
        grid.add(newMedia, 1, row++, 3, 1);
        Label notesLabel = label(Texts.get("personView.notes"));
        GridPane.setValignment(notesLabel, VPos.TOP);
        grid.add(notesLabel, 0, row);
        grid.add(notes, 1, row, 3, 1);
        Help.onRows(grid, mediaRow, row, "edit-media");
        Help.onRows(grid, row, row + 1, "edit-notes");

        ScrollPane scroll = new ScrollPane(grid);
        scroll.setFitToWidth(true);
        scroll.setPrefViewportHeight(480);
        getDialogPane().setContent(scroll);
        getDialogPane().setPrefWidth(700);
        ButtonType apply = Dialogs.button(Texts.get("common.apply"), ButtonBar.ButtonData.OK_DONE);
        getDialogPane().getButtonTypes().addAll(apply, Dialogs.cancelButton());

        setOnShown(e -> givenName.requestFocus());
        getDialogPane().lookupButton(apply).addEventFilter(ActionEvent.ACTION, e -> {
            if (!family.check() || !EditFields.checkDates(getDialogPane())) {
                e.consume(); // the red hint below the entry or date says what is wrong
                return;
            }
            if (nameDay != null && !nameDay.isValid()) {
                e.consume(); // the hint below the field says what is wrong
                nameDayError.setVisible(true);
                nameDayError.setManaged(true);
                nameDay.textField().requestFocus();
            }
        });
        setResultConverter(button -> button == apply
                ? new Result(collect(), newMedia.files(), portraitChange, family.links())
                : null);

        // undo/redo of this dialog's changes, top right in the header next to the name (user's wish)
        history = new FormHistory<>(getDialogPane(), this::state, this::restore);
        Dialogs.bookHeader(this, Help.button("edit-person"), Help.on(history.undoButton(), "edit-undo"),
                Help.on(history.redoButton(), "edit-undo"));
    }

    /**
     * Calls {@code onChange} with all inputs (see {@link #draft()}) whenever they change, so they can be saved
     * against a crash.
     */
    public void setOnDraftChange(Consumer<Map<String, String>> onChange) {
        history.setOnChange(() -> onChange.accept(draft()));
    }

    /** All inputs as texts (key → value), to save while the dialog is open and to {@link #applyDraft} later. */
    public Map<String, String> draft() {
        EditDraft draft = new EditDraft(new HashMap<>());
        draft.put("givenName", givenName.getText());
        draft.put("surname", surname.getText());
        draft.put("birthSurname", birthSurname.getText());
        draft.put("sex", sex.getValue() == null ? null : sex.getValue().name());
        draft.put("birth.date", birthDate.getText());
        draft.put("birth.place", birthPlace.state());
        baptism.saveDraft(draft, "baptism");
        firstCommunion.saveDraft(draft, "firstCommunion");
        confirmation.saveDraft(draft, "confirmation");
        draft.put("deceased", deceased.isSelected());
        draft.put("death.date", deathDate.getText());
        draft.put("death.place", deathPlace.state());
        for (int i = 0; i < partnerships.size(); i++) {
            partnerships.get(i).saveDraft(draft, "partnership." + i);
        }
        education.saveDraft(draft, "education");
        occupations.saveDraft(draft, "occupation");
        if (nameDay != null) {
            draft.put("nameDay", nameDay.textField().getText());
        }
        draft.put("noChildren", noChildren.isSelected());
        draft.put("noSiblings", noSiblings.isSelected());
        family.saveDraft(draft, "family");
        newMedia.saveDraft(draft, "media");
        notes.saveDraft(draft, "notes");
        if (lifeText != null) {
            lifeText.saveDraft(draft, "lifeText");
        }
        // a portrait from a new image is left out: the copied image is only kept when applying
        if (portraitChange != null && portraitChange.newImage() == null) {
            draft.put("portraitChanged", true);
            Portrait portrait = portraitChange.portrait();
            if (portrait != null) {
                draft.put("portraitFile", portrait.file());
                draft.put("portraitX", String.valueOf(portrait.x()));
                draft.put("portraitY", String.valueOf(portrait.y()));
                draft.put("portraitSize", String.valueOf(portrait.size()));
            }
        }
        return draft.values();
    }

    /**
     * Takes over inputs saved by {@link #draft()} (after a crash). It is one step of the dialog's undo, so
     * "Undo" goes back to the stored data.
     */
    public void applyDraft(Map<String, String> values) {
        EditDraft draft = new EditDraft(values);
        givenName.setText(draft.text("givenName"));
        surname.restore(draft.text("surname"), null);
        birthSurname.restore(draft.text("birthSurname"), null);
        try {
            sex.setValue(draft.get("sex") == null ? null : Sex.valueOf(draft.get("sex")));
        } catch (IllegalArgumentException e) {
            // unknown value: keep the stored sex
        }
        birthDate.setText(draft.text("birth.date"));
        birthPlace.restore(draft.place("birth.place"));
        baptism.loadDraft(draft, "baptism");
        firstCommunion.loadDraft(draft, "firstCommunion");
        confirmation.loadDraft(draft, "confirmation");
        deceased.setSelected(draft.flag("deceased"));
        deathDate.setText(draft.text("death.date"));
        deathPlace.restore(draft.place("death.place"));
        for (int i = 0; i < partnerships.size(); i++) {
            partnerships.get(i).loadDraft(draft, "partnership." + i);
        }
        education.loadDraft(draft, "education");
        occupations.loadDraft(draft, "occupation");
        if (nameDay != null) {
            nameDay.textField().setText(draft.text("nameDay"));
        }
        noChildren.setSelected(draft.flag("noChildren"));
        noSiblings.setSelected(draft.flag("noSiblings"));
        family.loadDraft(draft, "family");
        newMedia.loadDraft(draft, "media");
        notes.loadDraft(draft, "notes");
        if (lifeText != null) {
            lifeText.loadDraft(draft, "lifeText");
        }
        if (draft.flag("portraitChanged")) {
            try {
                portraitChange = draft.get("portraitFile") == null ? new PortraitChange(null, null)
                        : new PortraitChange(new Portrait(personId, draft.get("portraitFile"),
                        Double.parseDouble(draft.text("portraitX")), Double.parseDouble(draft.text("portraitY")),
                        Double.parseDouble(draft.text("portraitSize"))), null);
            } catch (IllegalArgumentException e) {
                portraitChange = null; // damaged values: keep the stored portrait
            }
            updatePortrait();
        }
        history.record();
    }

    /** Everything entered in the dialog, for undo/redo inside it. */
    private record State(String givenName, String surname, String birthSurname, Sex sex, String birthDate,
                         PlaceField.State birthPlace, EventFields.State baptism, EventFields.State firstCommunion,
                         EventFields.State confirmation, boolean deceased, String deathDate,
                         PlaceField.State deathPlace, List<PartnershipFields.State> partnerships, Object education,
                         Object occupations, String nameDay, boolean noChildren, boolean noSiblings, Object family,
                         List<File> media, Object notes, String lifeText, PortraitChange portrait) {
    }

    private State state() {
        return new State(givenName.getText(), surname.getText(), birthSurname.getText(), sex.getValue(),
                birthDate.getText(), birthPlace.state(), baptism.state(), firstCommunion.state(),
                confirmation.state(), deceased.isSelected(), deathDate.getText(), deathPlace.state(),
                partnerships.stream().map(PartnershipFields::state).toList(), education.state(),
                occupations.state(), nameDay == null ? null : nameDay.textField().getText(),
                noChildren.isSelected(), noSiblings.isSelected(), family.state(), newMedia.files(),
                notes.state(), lifeText == null ? null : lifeText.state(), portraitChange);
    }

    private void restore(State state) {
        givenName.setText(state.givenName());
        surname.restore(state.surname(), null);
        birthSurname.restore(state.birthSurname(), null);
        sex.setValue(state.sex());
        birthDate.setText(state.birthDate());
        birthPlace.restore(state.birthPlace());
        baptism.restore(state.baptism());
        firstCommunion.restore(state.firstCommunion());
        confirmation.restore(state.confirmation());
        deceased.setSelected(state.deceased());
        deathDate.setText(state.deathDate());
        deathPlace.restore(state.deathPlace());
        for (int i = 0; i < partnerships.size(); i++) {
            partnerships.get(i).restore(state.partnerships().get(i));
        }
        education.restore(state.education());
        occupations.restore(state.occupations());
        if (nameDay != null) {
            nameDay.textField().setText(state.nameDay());
        }
        noChildren.setSelected(state.noChildren());
        noSiblings.setSelected(state.noSiblings());
        family.restore(state.family());
        newMedia.restore(state.media());
        notes.restore(state.notes());
        if (lifeText != null) {
            lifeText.restore(state.lifeText());
        }
        portraitChange = state.portrait();
        updatePortrait();
    }

    private void choosePortrait() {
        List<File> addedImages = newMedia.files().stream()
                .filter(f -> MediaType.of(f.getName()) == MediaType.IMAGE).toList();
        portraits.choose(getDialogPane().getScene().getWindow(), portraitChange, addedImages).ifPresent(change -> {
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
                original.occupation(), // replaced by the occupation list (withOccupations)
                notes.values(),
                noChildren.isSelected(),
                noSiblings.isSelected(),
                nameDay != null ? nameDay.getValue() : original.nameDay(),
                emptyToNull(birthSurname.getText()),
                baptism.value(),
                firstCommunion.value(),
                confirmation.value(),
                partnerships.stream().map(PartnershipFields::value).toList(),
                education.values(),
                null,
                lifeText != null ? lifeText.value() : original.lifeText()).withOccupations(occupations.values());
    }

    private static ColumnConstraints grow() {
        ColumnConstraints c = new ColumnConstraints();
        c.setHgrow(Priority.ALWAYS);
        return c;
    }
}
