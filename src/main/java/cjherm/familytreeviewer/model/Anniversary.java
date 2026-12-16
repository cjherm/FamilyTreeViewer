package cjherm.familytreeviewer.model;

import java.time.LocalDate;
import java.time.MonthDay;
import java.time.YearMonth;
import java.util.ArrayList;
import java.util.Collection;
import java.util.Comparator;
import java.util.List;

/**
 * A calendar entry: birthday, death day or name day of a person on a certain day.
 * Only dates known to the day count; days on 29 February fall on 28 February in common
 * years.
 *
 * @param person the person
 * @param type   birthday, death day or name day
 * @param date   the day in the shown year
 * @param count  which anniversary it is (at least 1; 0 for name days)
 */
public record Anniversary(Person person, Type type, LocalDate date, int count) {

    public enum Type { BIRTH, DEATH, NAME_DAY }

    /** Birthdays and death days of the persons in the month (without name days). */
    public static List<Anniversary> inMonth(Collection<Person> persons, YearMonth month) {
        return inMonth(persons, month, false);
    }

    /**
     * All entries of the persons in the month, sorted by day, then birthday, death day, name day, then name.
     *
     * @param nameDays include the chosen name days as well
     */
    public static List<Anniversary> inMonth(Collection<Person> persons, YearMonth month, boolean nameDays) {
        List<Anniversary> result = new ArrayList<>();
        for (Person person : persons) {
            add(result, person, Type.BIRTH, person.getBirth(), month);
            if (person.isDeceased()) {
                add(result, person, Type.DEATH, person.getDeath(), month);
            }
            MonthDay nameDay = person.getNameDay();
            if (nameDays && nameDay != null && nameDay.getMonthValue() == month.getMonthValue()) {
                result.add(new Anniversary(person, Type.NAME_DAY, nameDay.atYear(month.getYear()), 0));
            }
        }
        result.sort(Comparator.comparing(Anniversary::date)
                .thenComparing(Anniversary::type)
                .thenComparing(a -> a.person().getFullName(), String.CASE_INSENSITIVE_ORDER));
        return result;
    }

    private static void add(List<Anniversary> result, Person person, Type type, Event event, YearMonth month) {
        LocalDate original = event == null ? null : GedcomDate.exactDay(event.date());
        if (original == null || original.getMonthValue() != month.getMonthValue()) {
            return;
        }
        int count = month.getYear() - original.getYear();
        if (count >= 1) {
            LocalDate date = MonthDay.from(original).atYear(month.getYear()); // 29 Feb → 28 Feb
            result.add(new Anniversary(person, type, date, count));
        }
    }
}
