package de.familytreeviewer.model;

import java.time.MonthDay;
import java.util.List;

/**
 * Bearbeitbare Angaben einer Person. Datumsangaben im GEDCOM-Format
 * (z. B. {@code 14 MAR 1920}, {@code ABT 1980}).
 *
 * @param birthSurname   Geburtsname, wenn er vom Nachnamen abweicht, sonst {@code null}
 * @param notes          Notizen in derselben Reihenfolge wie {@link Person#getNotes()};
 *                       ein leerer Eintrag löscht die Notiz, zusätzliche Einträge werden angelegt
 * @param noChildren     bekannt, dass die Person keine Kinder hat
 * @param noSiblings     bekannt, dass die Person keine Geschwister hat
 * @param nameDay        gewählter Namenstag, oder {@code null}
 * @param baptism        Taufe (nur Datum und Ort), oder {@code null}
 * @param firstCommunion Erstkommunion, oder {@code null}
 * @param confirmation   Konfirmation, oder {@code null}
 * @param partnerships   Angaben zu den Partnerschaften der Person; nur die aufgeführten
 *                       Familien werden geändert
 * @param occupation     erste Berufsbezeichnung; wird nur verwendet, wenn {@code occupations}
 *                       {@code null} ist (ältere Konstruktoren)
 * @param education      Bildungsabschnitte (leere werden nicht gespeichert), oder {@code null},
 *                       um die vorhandenen unverändert zu lassen
 * @param occupations    Berufe (leere werden nicht gespeichert), oder {@code null}: dann gilt
 *                       {@code occupation} für den ersten Beruf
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
        MonthDay nameDay,
        String birthSurname,
        Event baptism,
        Event firstCommunion,
        Event confirmation,
        List<Partnership> partnerships,
        List<Activity> education,
        List<Activity> occupations) {

    /**
     * Ereignisse einer Partnerschaft (GEDCOM-Familie); gelten für beide Partner.
     *
     * @param familyId   Kennung der Familie, z. B. {@code @F1@}
     * @param engagement Verlobung, oder {@code null}
     * @param marriage   Heirat, oder {@code null}
     * @param divorced   geschieden (auch ohne Datum und Ort)
     * @param divorce    Datum und Ort der Scheidung, oder {@code null}
     */
    public record Partnership(String familyId, Event engagement, Event marriage, boolean divorced, Event divorce) {

        /** Aktuelle Angaben der Familie. */
        public static Partnership of(Family family) {
            return new Partnership(family.getId(), plain(family.getEngagement()), plain(family.getMarriage()),
                    family.isDivorced(), plain(family.getDivorce()));
        }
    }

    public PersonData {
        notes = List.copyOf(notes);
        partnerships = List.copyOf(partnerships);
        education = education == null ? null : List.copyOf(education);
        occupations = occupations == null ? null : List.copyOf(occupations);
    }

    /**
     * Ohne Geburtsname, Taufe, Erstkommunion und Konfirmation (vorhandene werden beim
     * Speichern entfernt); Partnerschaften und Bildung bleiben unverändert.
     */
    public PersonData(String givenName, String surname, Sex sex, String birthDate, String birthPlace,
                      boolean deceased, String deathDate, String deathPlace, String occupation,
                      List<String> notes, boolean noChildren, boolean noSiblings, MonthDay nameDay) {
        this(givenName, surname, sex, birthDate, birthPlace, deceased, deathDate, deathPlace, occupation,
                notes, noChildren, noSiblings, nameDay, null, null, null, null, List.of(), null, null);
    }

    /** Wie oben, zusätzlich ohne Namenstag (ein vorhandener wird beim Speichern entfernt). */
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
                person.getNameDay(),
                person.getBirthSurname(),
                plain(person.getBaptism()),
                plain(person.getFirstCommunion()),
                plain(person.getConfirmation()),
                person.getSpouseFamilies().stream().map(Partnership::of).toList(),
                person.getEducation(),
                person.getOccupations());
    }

    /** Nur Datum und Ort (ohne Koordinaten), {@code null} wenn beides fehlt. */
    static Event plain(Event event) {
        return event == null || event.isEmpty() ? null : new Event(event.date(), event.place());
    }

    public PersonData withNoChildren(boolean value) {
        return new PersonData(givenName, surname, sex, birthDate, birthPlace, deceased, deathDate, deathPlace,
                occupation, notes, value, noSiblings, nameDay, birthSurname, baptism, firstCommunion,
                confirmation, partnerships, education, occupations);
    }

    public PersonData withNoSiblings(boolean value) {
        return new PersonData(givenName, surname, sex, birthDate, birthPlace, deceased, deathDate, deathPlace,
                occupation, notes, noChildren, value, nameDay, birthSurname, baptism, firstCommunion,
                confirmation, partnerships, education, occupations);
    }

    public PersonData withNameDay(MonthDay value) {
        return new PersonData(givenName, surname, sex, birthDate, birthPlace, deceased, deathDate, deathPlace,
                occupation, notes, noChildren, noSiblings, value, birthSurname, baptism, firstCommunion,
                confirmation, partnerships, education, occupations);
    }

    public PersonData withBirthSurname(String value) {
        return new PersonData(givenName, surname, sex, birthDate, birthPlace, deceased, deathDate, deathPlace,
                occupation, notes, noChildren, noSiblings, nameDay, value, baptism, firstCommunion,
                confirmation, partnerships, education, occupations);
    }

    public PersonData withChurchEvents(Event baptism, Event firstCommunion, Event confirmation) {
        return new PersonData(givenName, surname, sex, birthDate, birthPlace, deceased, deathDate, deathPlace,
                occupation, notes, noChildren, noSiblings, nameDay, birthSurname, baptism, firstCommunion,
                confirmation, partnerships, education, occupations);
    }

    public PersonData withPartnerships(List<Partnership> value) {
        return new PersonData(givenName, surname, sex, birthDate, birthPlace, deceased, deathDate, deathPlace,
                occupation, notes, noChildren, noSiblings, nameDay, birthSurname, baptism, firstCommunion,
                confirmation, value, education, occupations);
    }

    public PersonData withEducation(List<Activity> value) {
        return new PersonData(givenName, surname, sex, birthDate, birthPlace, deceased, deathDate, deathPlace,
                occupation, notes, noChildren, noSiblings, nameDay, birthSurname, baptism, firstCommunion,
                confirmation, partnerships, value, occupations);
    }

    public PersonData withOccupations(List<Activity> value) {
        String first = value.stream().map(Activity::name).filter(n -> n != null && !n.isBlank())
                .findFirst().orElse(null);
        return new PersonData(givenName, surname, sex, birthDate, birthPlace, deceased, deathDate, deathPlace,
                first, notes, noChildren, noSiblings, nameDay, birthSurname, baptism, firstCommunion,
                confirmation, partnerships, education, value);
    }
}
