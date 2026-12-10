package de.familytreeviewer.model;

import java.time.MonthDay;
import java.util.List;

/**
 * Bearbeitbare Angaben einer Person. Datumsangaben im GEDCOM-Format
 * (z. B. {@code 14 MAR 1920}, {@code ABT 1980}).
 *
 * @param notes      Notizen in derselben Reihenfolge wie {@link Person#getNotes()};
 *                   ein leerer Eintrag löscht die Notiz, zusätzliche Einträge werden angelegt
 * @param noChildren bekannt, dass die Person keine Kinder hat
 * @param noSiblings bekannt, dass die Person keine Geschwister hat
 * @param nameDay    gewählter Namenstag, oder {@code null}
 */
public record PersonData(
        String givenName,
        String surname,
        Sex sex,
        String birthDate,
        String birthPlace,
        boolean deceased,
        String deathDate,
        String deathPlace,
        String occupation,
        List<String> notes,
        boolean noChildren,
        boolean noSiblings,
        MonthDay nameDay) {

    public PersonData {
        notes = List.copyOf(notes);
    }

    /** Ohne Namenstag (ein vorhandener wird beim Speichern entfernt). */
    public PersonData(String givenName, String surname, Sex sex, String birthDate, String birthPlace,
                      boolean deceased, String deathDate, String deathPlace, String occupation,
                      List<String> notes, boolean noChildren, boolean noSiblings) {
        this(givenName, surname, sex, birthDate, birthPlace, deceased, deathDate, deathPlace, occupation,
                notes, noChildren, noSiblings, null);
    }

    /** Aktuelle Angaben einer Person. */
    public static PersonData of(Person person) {
        Event birth = person.getBirth();
        Event death = person.getDeath();
        return new PersonData(
                person.getGivenName(),
                person.getSurname(),
                person.getSex(),
                birth == null ? null : birth.date(),
                birth == null ? null : birth.place(),
                person.isDeceased(),
                death == null ? null : death.date(),
                death == null ? null : death.place(),
                person.getOccupation(),
                person.getNotes(),
                person.hasNoChildrenFlag(),
                person.hasNoSiblingsFlag(),
                person.getNameDay());
    }

    public PersonData withNoChildren(boolean value) {
        return new PersonData(givenName, surname, sex, birthDate, birthPlace, deceased,
                deathDate, deathPlace, occupation, notes, value, noSiblings, nameDay);
    }

    public PersonData withNoSiblings(boolean value) {
        return new PersonData(givenName, surname, sex, birthDate, birthPlace, deceased,
                deathDate, deathPlace, occupation, notes, noChildren, value, nameDay);
    }

    public PersonData withNameDay(MonthDay value) {
        return new PersonData(givenName, surname, sex, birthDate, birthPlace, deceased,
                deathDate, deathPlace, occupation, notes, noChildren, noSiblings, value);
    }
}
