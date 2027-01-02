package cjherm.familytreeviewer.ui.export;

import cjherm.familytreeviewer.model.Activity;
import cjherm.familytreeviewer.model.Event;
import cjherm.familytreeviewer.model.Family;
import cjherm.familytreeviewer.model.Person;
import cjherm.familytreeviewer.texts.Texts;
import cjherm.familytreeviewer.ui.format.LifeText;
import cjherm.familytreeviewer.ui.format.PersonFormat;
import cjherm.familytreeviewer.ui.person.NameDayField;
import cjherm.familytreeviewer.ui.person.PersonRows;

import java.time.LocalDate;
import java.util.ArrayList;
import java.util.List;

/**
 * What the PDF of a person says: the same sections and rows as the person page (see {@link PersonRows}), as plain
 * text. Left out are the media, the birthday hint and the notes about contradictions, which are help for editing.
 *
 * @param subtitle birth name, years and age in one line; empty if nothing is known
 * @param lifeText text about the life; empty if it is switched off or nothing is known
 */
record PersonSheet(String name, String subtitle, String lifeText, List<Section> sections) {

    record Section(String title, List<Row> rows) {
    }

    /**
     * @param label shown on the left, or {@code null} for text over the whole width
     * @param lines the value, one entry per line
     * @param gap   whether some space separates the row from the one above (e.g. the next partnership)
     */
    record Row(String label, List<String> lines, boolean gap) {
        Row(String label, String... lines) {
            this(label, List.of(lines), false);
        }

        Row withGap() {
            return new Row(label, lines, true);
        }
    }

    /**
     * @param nameDays whether name days are switched on in the Chronicle Preferences
     * @param lifeText whether the text about the life is switched on in the settings
     */
    static PersonSheet of(Person person, boolean nameDays, boolean lifeText, LocalDate today) {
        List<Section> sections = new ArrayList<>();
        for (PersonRows.Section section : PersonRows.sections(person, nameDays)) {
            sections.add(switch (section) {
                case PERSONAL_DATA -> new Section(Texts.get("personView.personalData"), personalData(person, nameDays));
                case EDUCATION -> new Section(Texts.get("personView.education"),
                        activities(person.getEducation(), Texts.get("personView.education")));
                case OCCUPATION -> new Section(Texts.get("personView.occupation"),
                        activities(person.getOccupations(), Texts.get("personView.occupation")));
                case PARENTS -> new Section(Texts.get("personView.parents"), parents(person));
                case SIBLINGS -> new Section(Texts.get("personView.siblings"), List.of(siblings(person)));
                case PARTNERS_AND_CHILDREN ->
                        new Section(Texts.get("personView.partnersAndChildren"), partnersAndChildren(person));
                case NOTES -> new Section(Texts.get("personView.notes"), notes(person));
            });
        }
        return new PersonSheet(PersonFormat.fullName(person), PersonFormat.subtitle(person, today),
                lifeText ? LifeText.shown(person) : "", sections);
    }

    private static List<Row> personalData(Person person, boolean nameDays) {
        List<Row> rows = new ArrayList<>();
        for (PersonRows.DataRow row : PersonRows.dataRows(person, nameDays)) {
            rows.add(switch (row) {
                case SEX -> new Row(Texts.get("personView.sex"), PersonFormat.sex(person.getSex()));
                case BIRTH -> event("event.birth", person.getBirth());
                case BAPTISM -> event("event.baptism", person.getBaptism());
                case FIRST_COMMUNION -> event("event.firstCommunion", person.getFirstCommunion());
                case CONFIRMATION -> event("event.confirmation", person.getConfirmation());
                case DEATH -> PersonRows.recorded(person.getDeath()) ? event("event.death", person.getDeath())
                        : new Row(Texts.get("event.death"), Texts.get("personView.deceased"));
                case NAME_DAY -> new Row(Texts.get("personView.nameDay"), NameDayField.longText(person.getNameDay()));
            });
        }
        return rows;
    }

    private static Row event(String key, Event event) {
        return new Row(Texts.get(key), PersonFormat.event(event));
    }

    /** @param fallback label for entries without a name */
    private static List<Row> activities(List<Activity> entries, String fallback) {
        List<Row> rows = new ArrayList<>();
        for (Activity entry : entries) {
            String name = entry.name() == null ? fallback : entry.name();
            List<String> lines = new ArrayList<>();
            if (entry.agency() != null) {
                lines.add(entry.agency());
            }
            if (entry.date() != null || entry.place() != null) {
                lines.add(PersonFormat.event(new Event(entry.date(), entry.place())));
            }
            rows.add(lines.isEmpty() ? new Row(null, name) : new Row(name, lines, false));
        }
        return rows;
    }

    private static List<Row> parents(Person person) {
        List<Row> rows = new ArrayList<>();
        for (Family family : person.getParentFamilies()) {
            if (family.getHusband() != null) {
                rows.add(new Row(Texts.get("personView.father"), PersonFormat.nameWithLifespan(family.getHusband())));
            }
            if (family.getWife() != null) {
                rows.add(new Row(Texts.get("personView.mother"), PersonFormat.nameWithLifespan(family.getWife())));
            }
        }
        return rows;
    }

    private static Row siblings(Person person) {
        List<Person> siblings = person.getSiblings();
        return siblings.isEmpty() ? new Row(null, Texts.get("conflict.flag.siblings")) // only shown with the flag
                : new Row(null, names(siblings), false);
    }

    private static List<Row> partnersAndChildren(Person person) {
        List<Row> rows = new ArrayList<>();
        if (person.hasNoChildrenFlag() && person.getNoChildrenConflicts().isEmpty()) {
            rows.add(new Row(null, Texts.get("conflict.flag.children")));
        }
        for (Family family : person.getSpouseFamilies()) {
            boolean first = true;
            for (PersonRows.FamilyRow familyRow : PersonRows.familyRows(person, family)) {
                Row row = switch (familyRow) {
                    case PARTNER -> new Row(Texts.get("personView.partner"),
                            PersonFormat.nameWithLifespan(family.getPartnerOf(person)));
                    case ENGAGEMENT -> event("event.engagement", family.getEngagement());
                    case MARRIAGE -> event("event.marriage", family.getMarriage());
                    case DIVORCE -> PersonRows.recorded(family.getDivorce())
                            ? event("event.divorce", family.getDivorce())
                            : new Row(Texts.get("event.divorce"), Texts.get("event.divorced"));
                    case CHILDREN -> family.getChildren().isEmpty()
                            ? new Row(Texts.get("personView.children"), Texts.get("personView.none"))
                            : new Row(Texts.get("personView.children"), names(family.getChildrenInBirthOrder()), false);
                };
                rows.add(first && !rows.isEmpty() ? row.withGap() : row);
                first = false;
            }
        }
        return rows;
    }

    private static List<Row> notes(Person person) {
        List<Row> rows = new ArrayList<>();
        for (String note : person.getNotes()) {
            Row row = new Row(null, note);
            rows.add(rows.isEmpty() ? row : row.withGap());
        }
        return rows;
    }

    private static List<String> names(List<Person> persons) {
        return persons.stream().map(PersonFormat::nameWithLifespan).toList();
    }
}
