package cjherm.familytreeviewer.model;

import java.time.LocalDate;
import java.time.MonthDay;
import java.util.ArrayList;
import java.util.Comparator;
import java.util.List;
import java.util.Objects;
import java.util.stream.Stream;

/**
 * Something in the chronicle that happened on today's day in an earlier year, or a name day. Only dates known to the
 * day count; 29 February falls on 28 February in common years, as in the calendar ({@link Anniversary}).
 *
 * @param persons whom it is about: one person, or for an engagement or marriage the known partners (one or two)
 * @param event   the event with its date and place; {@code null} for a name day
 * @param years   how many years ago (at least 1); 0 for a name day
 */
public record OnThisDay(Kind kind, List<Person> persons, Event event, int years) {

    /** In the order in which they are listed. */
    public enum Kind {
        /** Birthday of a living person, who turns {@link #years}. */
        BIRTHDAY,
        /** Birthday of a deceased person, who would have turned {@link #years}. */
        BIRTHDAY_DECEASED,
        /** Birth of somebody too long ago to speak of a birthday (see {@link Age#MAX_PLAUSIBLE_AGE}). */
        BORN,
        MARRIAGE, ENGAGEMENT, BAPTISM, FIRST_COMMUNION, CONFIRMATION, DEATH, NAME_DAY
    }

    /** 25, 50, 75, 100, … years. */
    public boolean isRound() {
        return years > 0 && years % 25 == 0;
    }

    /**
     * Everything on this day: round anniversaries first, then by kind, the most recent first. Divorces and the marriages
     * of divorced couples are left out: this is a friendly welcome.
     *
     * @param nameDays include the chosen name days as well
     */
    public static List<OnThisDay> on(FamilyTree tree, LocalDate today, boolean nameDays) {
        List<OnThisDay> result = new ArrayList<>();
        for (Person person : tree.getPersons()) {
            List<Person> one = List.of(person);
            add(result, Kind.BORN, one, person.getBirth(), today);
            add(result, Kind.BAPTISM, one, person.getBaptism(), today);
            add(result, Kind.FIRST_COMMUNION, one, person.getFirstCommunion(), today);
            add(result, Kind.CONFIRMATION, one, person.getConfirmation(), today);
            add(result, Kind.DEATH, one, person.getDeath(), today);
            if (nameDays && person.getNameDay() != null && isDay(person.getNameDay(), today)) {
                result.add(new OnThisDay(Kind.NAME_DAY, one, null, 0));
            }
        }
        for (Family family : tree.getFamilies()) {
            List<Person> partners = Stream.of(family.getHusband(), family.getWife()).filter(Objects::nonNull).toList();
            if (!partners.isEmpty() && !family.isDivorced()) {
                add(result, Kind.ENGAGEMENT, partners, family.getEngagement(), today);
                add(result, Kind.MARRIAGE, partners, family.getMarriage(), today);
            }
        }
        result.sort(Comparator.comparing((OnThisDay o) -> !o.isRound())
                .thenComparing(OnThisDay::kind)
                .thenComparing(OnThisDay::years)
                .thenComparing(o -> o.persons().get(0).getFullName(), String.CASE_INSENSITIVE_ORDER));
        return result;
    }

    private static void add(List<OnThisDay> result, Kind kind, List<Person> persons, Event event, LocalDate today) {
        LocalDate day = event == null ? null : GedcomDate.exactDay(event.date());
        if (day == null || !isDay(MonthDay.from(day), today) || day.getYear() >= today.getYear()) {
            return;
        }
        int years = today.getYear() - day.getYear();
        Kind shown = kind != Kind.BORN || years > Age.MAX_PLAUSIBLE_AGE ? kind
                : persons.get(0).isDeceased() ? Kind.BIRTHDAY_DECEASED : Kind.BIRTHDAY;
        result.add(new OnThisDay(shown, persons, event, years));
    }

    private static boolean isDay(MonthDay day, LocalDate today) {
        return day.atYear(today.getYear()).equals(today); // 29 Feb → 28 Feb
    }
}
