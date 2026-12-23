package cjherm.familytreeviewer.ui.calendar;

import cjherm.familytreeviewer.model.Anniversary;
import cjherm.familytreeviewer.model.Person;

import java.time.YearMonth;
import java.util.List;
import java.util.Set;

/**
 * Which entries the calendar (page and PDF) shows: the chosen persons, with or without deceased ones, and the chosen kinds of
 * days. No JavaFX here, so it can be tested.
 *
 * @param selection IDs of the chosen persons, {@code null} = all
 * @param deceased  deceased persons are shown too; without them there are no death days
 * @param nameDays  name days are shown (only if they are switched on in the settings)
 */
public record CalendarFilter(Set<String> selection, boolean deceased, boolean birthdays, boolean deathDays,
                      boolean nameDays) {

    /** The persons whose days are shown. */
    List<Person> shown(List<Person> all) {
        return all.stream()
                .filter(p -> selection == null || selection.contains(p.getId()))
                .filter(p -> deceased || !p.isDeceased())
                .toList();
    }

    /** How many of the persons are chosen. */
    public long chosenCount(List<Person> all) {
        return selection == null ? all.size() : all.stream().filter(p -> selection.contains(p.getId())).count();
    }

    /** The entries of the month, in the order of {@link Anniversary#inMonth}. */
    public List<Anniversary> entries(List<Person> all, YearMonth month) {
        return Anniversary.inMonth(shown(all), month, nameDays)
                .stream()
                .filter(a -> switch (a.type()) {
                    case BIRTH -> birthdays;
                    case DEATH -> deathDays;
                    case NAME_DAY -> true;
                })
                .toList();
    }
}
