package de.familytreeviewer.model;

import java.util.List;

/**
 * Bearbeitbare Angaben einer Person. Datumsangaben im GEDCOM-Format
 * (z. B. {@code 14 MAR 1920}, {@code ABT 1980}).
 *
 * @param notes Notizen in derselben Reihenfolge wie {@link Person#getNotes()};
 *              ein leerer Eintrag löscht die Notiz, zusätzliche Einträge werden angelegt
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
        List<String> notes) {

    public PersonData {
        notes = List.copyOf(notes);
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
                person.getNotes());
    }
}
