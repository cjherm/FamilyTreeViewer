package cjherm.familytreeviewer.model;

import java.time.DateTimeException;
import java.time.LocalDate;
import java.time.MonthDay;
import java.time.temporal.ChronoUnit;
import java.util.List;
import java.util.Optional;
import java.util.OptionalInt;

/**
 * Age of a person, computed from the birth date and, if any, the death date (never stored).
 * Living persons get their age on the reference day, deceased persons their age at death.
 * <p>
 * Imprecise GEDCOM dates are treated as a span ("1920" = some time in 1920), which yields a
 * smallest and a largest possible age.
 *
 * @param min       smallest possible age, or {@code null} if unknown (e.g. born "after 1920")
 * @param max       largest possible age, or {@code null} if unknown (e.g. born "before 1920")
 * @param approx    {@code true} if a date is only approximate ("ca."); then {@link #estimate()} applies
 * @param deceased  {@code true}: age at death
 */
public record Age(Integer min, Integer max, boolean approx, boolean deceased) {

    /** Living persons who would be older than this probably just lack a death date. */
    public static final int MAX_PLAUSIBLE_AGE = 110;
    /** An upcoming birthday is shown this many days in advance. */
    public static final int BIRTHDAY_LEAD_DAYS = 14;
    /** For deceased persons only on the day before and on the birthday itself. */
    public static final int BIRTHDAY_LEAD_DAYS_DECEASED = 1;

    private static final List<String> MONTHS = List.of(
            "JAN", "FEB", "MAR", "APR", "MAY", "JUN", "JUL", "AUG", "SEP", "OCT", "NOV", "DEC");

    /** How precisely the age is known. */
    public enum Kind { EXACT, RANGE, APPROX, AT_LEAST, AT_MOST }

    public Kind kind() {
        if (min != null && max != null) {
            if (approx) {
                return Kind.APPROX;
            }
            return min.equals(max) ? Kind.EXACT : Kind.RANGE;
        }
        return min != null ? Kind.AT_LEAST : Kind.AT_MOST;
    }

    /** Estimated age for approximate dates (middle of the possible range, rounded up). */
    public int estimate() {
        return (min + max + 1) / 2;
    }

    public static Optional<Age> of(Person person, LocalDate today) {
        return of(date(person.getBirth()), person.isDeceased(), date(person.getDeath()), today);
    }

    /**
     * @param birth    birth date in GEDCOM format, or {@code null}
     * @param deceased whether the person is deceased (even without a death date)
     * @param death    death date in GEDCOM format, or {@code null}
     * @return the age, or empty if it cannot be given sensibly (no birth date, deceased
     *         without death date, contradicting dates, supposedly living persons over
     *         {@link #MAX_PLAUSIBLE_AGE} years)
     */
    public static Optional<Age> of(String birth, boolean deceased, String death, LocalDate today) {
        Span born = Span.parse(birth);
        Span end = deceased ? Span.parse(death) : Span.exact(today);
        if (born == null || end == null) {
            return Optional.empty();
        }
        Integer min = born.latest != null && end.earliest != null ? years(born.latest, end.earliest) : null;
        Integer max = born.earliest != null && end.latest != null ? years(born.earliest, end.latest) : null;
        if ((min == null && max == null) || (max != null && max < 0)) {
            return Optional.empty();
        }
        if (min != null && min < 0) {
            min = 0;
        }
        if (!deceased && min != null && min > MAX_PLAUSIBLE_AGE) {
            return Optional.empty();
        }
        return Optional.of(new Age(min, max, born.approx || end.approx, deceased));
    }

    /**
     * Days until the next birthday (0 = today) if it is close enough: for living persons at most
     * {@link #BIRTHDAY_LEAD_DAYS} days, for deceased persons only the day before and the birthday
     * ({@link #BIRTHDAY_LEAD_DAYS_DECEASED}). Only with an exactly known birthday; persons born on
     * 29 February celebrate on 28 February in common years.
     */
    public static OptionalInt daysUntilBirthday(Person person, LocalDate today) {
        return daysUntilBirthday(date(person.getBirth()), person.isDeceased(), today);
    }

    public static OptionalInt daysUntilBirthday(String birth, boolean deceased, LocalDate today) {
        Span born = Span.parse(birth);
        if (born == null || born.approx || born.earliest == null || !born.earliest.equals(born.latest)
                || (!deceased && of(birth, false, null, today).isEmpty())) {
            return OptionalInt.empty();
        }
        MonthDay day = MonthDay.from(born.earliest);
        LocalDate next = day.atYear(today.getYear()); // 29 Feb becomes 28 Feb in common years
        if (next.isBefore(today)) {
            next = day.atYear(today.getYear() + 1);
        }
        long days = ChronoUnit.DAYS.between(today, next);
        int lead = deceased ? BIRTHDAY_LEAD_DAYS_DECEASED : BIRTHDAY_LEAD_DAYS;
        return days <= lead ? OptionalInt.of((int) days) : OptionalInt.empty();
    }

    private static int years(LocalDate from, LocalDate to) {
        return (int) ChronoUnit.YEARS.between(from, to);
    }

    private static String date(Event event) {
        return event == null ? null : event.date();
    }

    // --- GEDCOM date as a span -----------------------------------------------------

    /**
     * Earliest and latest possible day of a GEDCOM date; {@code null} = open
     * (e.g. "before 1920" has no earliest day).
     */
    record Span(LocalDate earliest, LocalDate latest, boolean approx) {

        static Span exact(LocalDate day) {
            return new Span(day, day, false);
        }

        /** @return the span, or {@code null} if no date can be recognised */
        static Span parse(String gedcomDate) {
            if (gedcomDate == null || gedcomDate.isBlank()) {
                return null;
            }
            String text = gedcomDate.toUpperCase().replaceAll("\\(.*?\\)", " ").replaceAll("@#D[A-Z ]+@", " ").trim();
            String[] tokens = text.split("\\s+");
            if (tokens.length == 0 || tokens[0].isEmpty()) {
                return null;
            }
            String qualifier = tokens[0];
            String rest = text.substring(qualifier.length()).trim();
            switch (qualifier) {
                case "ABT", "CAL", "EST" -> {
                    Span s = simple(rest);
                    return s == null ? null : new Span(s.earliest, s.latest, true);
                }
                case "BEF" -> {
                    Span s = simple(rest);
                    return s == null ? null : new Span(null, s.earliest.minusDays(1), false);
                }
                case "AFT" -> {
                    Span s = simple(rest);
                    return s == null ? null : new Span(s.latest.plusDays(1), null, false);
                }
                case "BET", "FROM" -> {
                    String[] parts = rest.split("\\s+(AND|TO)\\s+", 2);
                    Span from = simple(parts[0]);
                    Span to = parts.length > 1 ? simple(parts[1]) : null;
                    if (from == null) {
                        return to;
                    }
                    return new Span(from.earliest, to != null ? to.latest : from.latest, false);
                }
                case "INT", "TO" -> {
                    return simple(rest);
                }
                default -> {
                    return simple(text);
                }
            }
        }

        /** Simple date: {@code [[day] month] year}. */
        private static Span simple(String text) {
            int day = 0;
            int month = 0;
            Integer year = null;
            for (String token : text.trim().split("\\s+")) {
                int monthIndex = MONTHS.indexOf(token);
                if (monthIndex >= 0) {
                    month = monthIndex + 1;
                } else if (token.matches("\\d{1,2}") && month == 0 && year == null) {
                    day = Integer.parseInt(token);
                } else if (token.matches("\\d{3,4}(/\\d{1,2})?")) {
                    year = Integer.parseInt(token.replaceAll("/.*", ""));
                }
            }
            if (year == null) {
                return null;
            }
            try {
                if (month == 0) {
                    return new Span(LocalDate.of(year, 1, 1), LocalDate.of(year, 12, 31), false);
                }
                LocalDate first = LocalDate.of(year, month, 1);
                if (day == 0) {
                    return new Span(first, first.withDayOfMonth(first.lengthOfMonth()), false);
                }
                return exact(LocalDate.of(year, month, day));
            } catch (DateTimeException e) {
                return null; // e.g. 31 FEB
            }
        }
    }
}
