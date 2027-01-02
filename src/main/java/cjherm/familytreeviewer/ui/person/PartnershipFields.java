package cjherm.familytreeviewer.ui.person;

import cjherm.familytreeviewer.model.Family;
import cjherm.familytreeviewer.model.Person;
import cjherm.familytreeviewer.model.PersonData;
import cjherm.familytreeviewer.model.PlaceSuggestions;
import cjherm.familytreeviewer.texts.Texts;
import cjherm.familytreeviewer.ui.common.Styles;
import cjherm.familytreeviewer.ui.format.PersonFormat;
import javafx.geometry.VPos;
import javafx.scene.control.CheckBox;
import javafx.scene.control.Label;
import javafx.scene.layout.GridPane;
import javafx.scene.layout.VBox;

import static cjherm.familytreeviewer.ui.person.EditFields.label;

/**
 * Engagement, marriage and divorce of a partnership in the person edit dialog (they apply to both partners): of an
 * existing family, or of a partner just entered in the dialog (the family is only created when applying).
 */
final class PartnershipFields {

    private final String familyId;
    private final Person partner;
    private final String partnerName;
    private final EventFields engagement;
    private final EventFields marriage;
    private final CheckBox divorced = new CheckBox(Texts.get("event.divorced"));
    private final EventFields divorce;

    PartnershipFields(Family family, Person partner, PlaceSuggestions places) {
        PersonData.Partnership data = PersonData.Partnership.of(family);
        familyId = family.getId();
        this.partner = partner;
        partnerName = partner == null ? null : PersonFormat.fullName(partner);
        engagement = new EventFields(data.engagement(), places);
        marriage = new EventFields(data.marriage(), places);
        divorce = new EventFields(data.divorce(), places);
        divorced.setSelected(data.divorced());
        bindDivorce();
    }

    /** Empty fields for a partner entered in the dialog. */
    PartnershipFields(PlaceSuggestions places) {
        familyId = null;
        partner = null;
        partnerName = null;
        engagement = new EventFields(null, places);
        marriage = new EventFields(null, places);
        divorce = new EventFields(null, places);
        bindDivorce();
    }

    /** The other partner of an existing family, or {@code null}. */
    Person partner() {
        return partner;
    }

    private void bindDivorce() {
        divorce.date.disableProperty().bind(divorced.selectedProperty().not());
        divorce.place.disableProperty().bind(divorced.selectedProperty().not());
    }

    int addTo(GridPane grid, int row) {
        Label title = Styles.bold(partnerName == null ? Texts.get("personEdit.partnershipUnknown")
                : Texts.get("personEdit.partnershipWith", partnerName));
        grid.add(new VBox(2, title, Styles.hint(partnerName == null ? Texts.get("personEdit.appliesToFamily")
                : Texts.get("personEdit.appliesTo", partnerName))), 1, row++, 3, 1);
        return addEventsTo(grid, row);
    }

    /** Only the rows of engagement, marriage and divorce (label, date, place). */
    int addEventsTo(GridPane grid, int row) {
        row = engagement.addTo(grid, row, Texts.get("event.engagement"));
        row = marriage.addTo(grid, row, Texts.get("event.marriage"));
        Label divorceLabel = label(Texts.get("event.divorce"));
        divorceLabel.setWrapText(true); // longer than the column
        GridPane.setValignment(divorceLabel, VPos.TOP);
        grid.add(divorceLabel, 0, row, 1, 2);
        grid.add(divorced, 1, row++);
        grid.add(divorce.dateCell(), 1, row);
        grid.add(divorce.place, 2, row++, 2, 1);
        return row;
    }

    /** The input, for undo. */
    record State(EventFields.State engagement, EventFields.State marriage, boolean divorced,
                 EventFields.State divorce) {
    }

    State state() {
        return new State(engagement.state(), marriage.state(), divorced.isSelected(), divorce.state());
    }

    void restore(State state) {
        engagement.restore(state.engagement());
        marriage.restore(state.marriage());
        divorced.setSelected(state.divorced());
        divorce.restore(state.divorce());
    }

    void saveDraft(EditDraft draft, String key) {
        engagement.saveDraft(draft, key + ".engagement");
        marriage.saveDraft(draft, key + ".marriage");
        draft.put(key + ".divorced", divorced.isSelected());
        divorce.saveDraft(draft, key + ".divorce");
    }

    void loadDraft(EditDraft draft, String key) {
        engagement.loadDraft(draft, key + ".engagement");
        marriage.loadDraft(draft, key + ".marriage");
        divorced.setSelected(draft.flag(key + ".divorced"));
        divorce.loadDraft(draft, key + ".divorce");
    }

    /** Whether anything was entered (a date, a place or "divorced"). */
    boolean hasInput() {
        return divorced.isSelected() || engagement.value() != null || marriage.value() != null
                || divorce.value() != null;
    }

    PersonData.Partnership value() {
        boolean isDivorced = divorced.isSelected();
        return new PersonData.Partnership(familyId, engagement.value(), marriage.value(), isDivorced,
                isDivorced ? divorce.value() : null);
    }
}
