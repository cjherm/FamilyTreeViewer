package cjherm.familytreeviewer.model;

import java.time.MonthDay;
import java.util.List;

/**
 * Editable data of a person. Dates in GEDCOM format
 * (e.g. {@code 14 MAR 1920}, {@code ABT 1980}).
 *
 * @param birthSurname   birth name if it differs from the surname, otherwise {@code null}
 * @param notes          notes in the same order as {@link Person#getNotes()};
 *                       an empty entry deletes the note, additional entries are created
 * @param noChildren     known that the person has no children
 * @param noSiblings     known that the person has no siblings
 * @param nameDay        chosen name day, or {@code null}
 * @param baptism        baptism (date and place only), or {@code null}
 * @param firstCommunion first communion, or {@code null}
 * @param confirmation   confirmation, or {@code null}
 * @param partnerships   data on the person's partnerships; only the listed families are
 *                       changed
 * @param occupation     first job title; only used if {@code occupations} is {@code null}
 *                       (older constructors)
 * @param education      education stages (empty ones are not saved), or {@code null} to
 *                       leave the existing ones unchanged
 * @param occupations    occupations (empty ones are not saved), or {@code null}: then
 *                       {@code occupation} applies to the first occupation
 * @param lifeText       text about the life written by the user, empty for the one made from the
 *                       data, or {@code null} to leave it unchanged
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
        List<Activity> occupations,
        String lifeText) {

    /**
     * Events of a partnership (GEDCOM family); they apply to both partners.
     *
     * @param familyId   identifier of the family, e.g. {@code @F1@}
     * @param engagement engagement, or {@code null}
     * @param marriage   marriage, or {@code null}
     * @param divorced   divorced (even without date and place)
     * @param divorce    date and place of the divorce, or {@code null}
     */
    public record Partnership(String familyId, Event engagement, Event marriage, boolean divorced, Event divorce) {

        /** Current data of the family. */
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

    /** Leaves the text about the life unchanged. */
    public PersonData(String givenName, String surname, Sex sex, String birthDate, String birthPlace,
                      boolean deceased, String deathDate, String deathPlace, String occupation,
                      List<String> notes, boolean noChildren, boolean noSiblings, MonthDay nameDay,
                      String birthSurname, Event baptism, Event firstCommunion, Event confirmation,
                      List<Partnership> partnerships, List<Activity> education, List<Activity> occupations) {
        this(givenName, surname, sex, birthDate, birthPlace, deceased, deathDate, deathPlace, occupation,
                notes, noChildren, noSiblings, nameDay, birthSurname, baptism, firstCommunion, confirmation,
                partnerships, education, occupations, null);
    }

    /**
     * Without birth name, baptism, first communion and confirmation (existing ones are removed
     * on save); partnerships and education stay unchanged.
     */
    public PersonData(String givenName, String surname, Sex sex, String birthDate, String birthPlace,
                      boolean deceased, String deathDate, String deathPlace, String occupation,
                      List<String> notes, boolean noChildren, boolean noSiblings, MonthDay nameDay) {
        this(givenName, surname, sex, birthDate, birthPlace, deceased, deathDate, deathPlace, occupation,
                notes, noChildren, noSiblings, nameDay, null, null, null, null, List.of(), null, null);
    }

    /** As above, and also without name day (an existing one is removed on save). */
    public PersonData(String givenName, String surname, Sex sex, String birthDate, String birthPlace,
                      boolean deceased, String deathDate, String deathPlace, String occupation,
                      List<String> notes, boolean noChildren, boolean noSiblings) {
        this(givenName, surname, sex, birthDate, birthPlace, deceased, deathDate, deathPlace, occupation,
                notes, noChildren, noSiblings, null);
    }

    /** Current data of a person. */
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
                person.getOccupations(),
                person.getLifeText() == null ? "" : person.getLifeText());
    }

    /** Date and place only (without coordinates), {@code null} if both are missing. */
    static Event plain(Event event) {
        return event == null || event.isEmpty() ? null : new Event(event.date(), event.place());
    }

    public PersonData withNoChildren(boolean value) {
        return new PersonData(givenName, surname, sex, birthDate, birthPlace, deceased, deathDate, deathPlace,
                occupation, notes, value, noSiblings, nameDay, birthSurname, baptism, firstCommunion,
                confirmation, partnerships, education, occupations, lifeText);
    }

    public PersonData withNoSiblings(boolean value) {
        return new PersonData(givenName, surname, sex, birthDate, birthPlace, deceased, deathDate, deathPlace,
                occupation, notes, noChildren, value, nameDay, birthSurname, baptism, firstCommunion,
                confirmation, partnerships, education, occupations, lifeText);
    }

    public PersonData withNameDay(MonthDay value) {
        return new PersonData(givenName, surname, sex, birthDate, birthPlace, deceased, deathDate, deathPlace,
                occupation, notes, noChildren, noSiblings, value, birthSurname, baptism, firstCommunion,
                confirmation, partnerships, education, occupations, lifeText);
    }

    PersonData withBirthSurname(String value) {
        return new PersonData(givenName, surname, sex, birthDate, birthPlace, deceased, deathDate, deathPlace,
                occupation, notes, noChildren, noSiblings, nameDay, value, baptism, firstCommunion,
                confirmation, partnerships, education, occupations, lifeText);
    }

    PersonData withChurchEvents(Event baptism, Event firstCommunion, Event confirmation) {
        return new PersonData(givenName, surname, sex, birthDate, birthPlace, deceased, deathDate, deathPlace,
                occupation, notes, noChildren, noSiblings, nameDay, birthSurname, baptism, firstCommunion,
                confirmation, partnerships, education, occupations, lifeText);
    }

    PersonData withPartnerships(List<Partnership> value) {
        return new PersonData(givenName, surname, sex, birthDate, birthPlace, deceased, deathDate, deathPlace,
                occupation, notes, noChildren, noSiblings, nameDay, birthSurname, baptism, firstCommunion,
                confirmation, value, education, occupations, lifeText);
    }

    PersonData withEducation(List<Activity> value) {
        return new PersonData(givenName, surname, sex, birthDate, birthPlace, deceased, deathDate, deathPlace,
                occupation, notes, noChildren, noSiblings, nameDay, birthSurname, baptism, firstCommunion,
                confirmation, partnerships, value, occupations, lifeText);
    }

    public PersonData withOccupations(List<Activity> value) {
        String first = value.stream().map(Activity::name).filter(n -> n != null && !n.isBlank())
                .findFirst().orElse(null);
        return new PersonData(givenName, surname, sex, birthDate, birthPlace, deceased, deathDate, deathPlace,
                first, notes, noChildren, noSiblings, nameDay, birthSurname, baptism, firstCommunion,
                confirmation, partnerships, education, value, lifeText);
    }

    /** @param value the user's own text, or empty for the one made from the data */
    public PersonData withLifeText(String value) {
        return new PersonData(givenName, surname, sex, birthDate, birthPlace, deceased, deathDate, deathPlace,
                occupation, notes, noChildren, noSiblings, nameDay, birthSurname, baptism, firstCommunion,
                confirmation, partnerships, education, occupations, value);
    }
}
