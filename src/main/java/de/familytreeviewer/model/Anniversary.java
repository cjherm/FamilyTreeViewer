package de.familytreeviewer.model;

import java.time.LocalDate;
import java.time.MonthDay;
import java.time.YearMonth;
import java.util.ArrayList;
import java.util.Collection;
import java.util.Comparator;
import java.util.List;

/**
 * Ein Eintrag im Kalender: Geburtstag, Todestag oder Namenstag einer Person an einem bestimmten Tag.
 * Nur taggenau bekannte Daten zählen; am 29. Februar liegende Tage fallen in Nicht-Schaltjahren
 * auf den 28. Februar.
 *
 * @param person die Person
 * @param type   Geburts-, Todes- oder Namenstag
 * @param date   der Tag im angezeigten Jahr
 * @param count  der wievielte Jahrestag (mindestens 1; bei Namenstagen 0)
 */
public record Anniversary(Person person, Type type, LocalDate date, int count) {

    public enum Type { BIRTH, DEATH, NAME_DAY }

    /** Geburts- und Todestage der Personen im Monat (ohne Namenstage). */
    public static List<Anniversary> inMonth(Collection<Person> persons, YearMonth month) {
        return inMonth(persons, month, false);
    }

    /**
     * Alle Einträge der Personen im Monat, nach Tag, dann Geburts-, Todes-, Namenstag, dann Name sortiert.
     *
     * @param nameDays auch die gewählten Namenstage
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
            LocalDate date = MonthDay.from(original).atYear(month.getYear()); // 29.02. → 28.02.
            result.add(new Anniversary(person, type, date, count));
        }
    }
}
