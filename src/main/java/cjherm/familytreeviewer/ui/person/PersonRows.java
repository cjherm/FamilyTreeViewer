package cjherm.familytreeviewer.ui.person;

import cjherm.familytreeviewer.model.Event;
import cjherm.familytreeviewer.model.Family;
import cjherm.familytreeviewer.model.Person;
import cjherm.familytreeviewer.model.Sex;

import java.util.ArrayList;
import java.util.List;

/**
 * Which sections and rows the person page and the PDF of a person show (no JavaFX here, so it can be tested). Sections and rows
 * without data are left out (user's wish 2026-12-16): no "unknown" or "none recorded". Only the explicit
 * "no siblings"/"no children" flags are shown, and "deceased" without a date. The media section decides
 * for itself and always comes last.
 */
public final class PersonRows {

    /** The sections in the order they are shown. */
    public enum Section { PERSONAL_DATA, EDUCATION, OCCUPATION, PARENTS, SIBLINGS, PARTNERS_AND_CHILDREN, NOTES }

    /** Rows of the personal data. */
    public enum DataRow { SEX, BIRTH, BAPTISM, FIRST_COMMUNION, CONFIRMATION, DEATH, NAME_DAY }

    /** Rows of one partnership. */
    public enum FamilyRow { PARTNER, ENGAGEMENT, MARRIAGE, DIVORCE, CHILDREN }

    private PersonRows() {
    }

    /** @param nameDays whether name days are switched on in the settings */
    public static List<Section> sections(Person person, boolean nameDays) {
        List<Section> sections = new ArrayList<>();
        if (!dataRows(person, nameDays).isEmpty()) {
            sections.add(Section.PERSONAL_DATA);
        }
        if (!person.getEducation().isEmpty()) {
            sections.add(Section.EDUCATION);
        }
        if (!person.getOccupations().isEmpty()) {
            sections.add(Section.OCCUPATION);
        }
        if (person.getParentFamilies().stream().anyMatch(f -> f.getHusband() != null || f.getWife() != null)) {
            sections.add(Section.PARENTS);
        }
        if (!person.getSiblings().isEmpty() || person.hasNoSiblingsFlag()) {
            sections.add(Section.SIBLINGS);
        }
        if (person.hasNoChildrenFlag()
                || person.getSpouseFamilies().stream().anyMatch(f -> !familyRows(person, f).isEmpty())) {
            sections.add(Section.PARTNERS_AND_CHILDREN);
        }
        if (!person.getNotes().isEmpty()) {
            sections.add(Section.NOTES);
        }
        return sections;
    }

    public static List<DataRow> dataRows(Person person, boolean nameDays) {
        List<DataRow> rows = new ArrayList<>();
        if (person.getSex() != Sex.UNKNOWN) {
            rows.add(DataRow.SEX);
        }
        addIfRecorded(rows, DataRow.BIRTH, person.getBirth());
        addIfRecorded(rows, DataRow.BAPTISM, person.getBaptism());
        addIfRecorded(rows, DataRow.FIRST_COMMUNION, person.getFirstCommunion());
        addIfRecorded(rows, DataRow.CONFIRMATION, person.getConfirmation());
        if (person.isDeceased()) {
            rows.add(DataRow.DEATH); // deceased without date and place is still information
        }
        if (nameDays && person.getNameDay() != null) {
            rows.add(DataRow.NAME_DAY);
        }
        return rows;
    }

    /** Rows of a partnership of the person; empty = the partnership is not shown. */
    public static List<FamilyRow> familyRows(Person person, Family family) {
        List<FamilyRow> rows = new ArrayList<>();
        if (family.getPartnerOf(person) != null) {
            rows.add(FamilyRow.PARTNER);
        }
        addIfRecorded(rows, FamilyRow.ENGAGEMENT, family.getEngagement());
        addIfRecorded(rows, FamilyRow.MARRIAGE, family.getMarriage());
        if (family.isDivorced()) {
            rows.add(FamilyRow.DIVORCE); // divorced without date and place is still information
        }
        if (!family.getChildren().isEmpty() || person.hasNoChildrenFlag()) {
            rows.add(FamilyRow.CHILDREN); // with the flag and no children: "none"
        }
        return rows;
    }

    /** Whether the event has a date or place. */
    public static boolean recorded(Event event) {
        return event != null && !event.isEmpty();
    }

    private static <T> void addIfRecorded(List<T> rows, T row, Event event) {
        if (recorded(event)) {
            rows.add(row);
        }
    }
}
