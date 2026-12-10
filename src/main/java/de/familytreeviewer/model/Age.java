package de.familytreeviewer.model;

import java.time.DateTimeException;
import java.time.LocalDate;
import java.time.MonthDay;
import java.time.temporal.ChronoUnit;
import java.util.List;
import java.util.Optional;
import java.util.OptionalInt;

/**
 * Alter einer Person, berechnet aus Geburts- und ggf. Sterbedatum (nie gespeichert).
 * Lebende Personen bekommen ihr Alter am Stichtag, Verstorbene ihr Alter beim Tod.
 * <p>
 * Ungenaue GEDCOM-Daten werden als Zeitraum gerechnet („1920“ = irgendwann 1920), daraus ergibt
 * sich ein kleinstes und ein größtes mögliches Alter.
 *
 * @param min       kleinstmögliches Alter, oder {@code null}, wenn unbekannt (z. B. „nach 1920“ geboren)
 * @param max       größtmögliches Alter, oder {@code null}, wenn unbekannt (z. B. „vor 1920“ geboren)
 * @param approx    {@code true}, wenn ein Datum nur ungefähr ist („ca.“); dann gilt {@link #estimate()}
 * @param deceased  {@code true}: Alter beim Tod
 */
public record Age(Integer min, Integer max, boolean approx, boolean deceased) {

    /** Lebende, die rechnerisch älter wären, haben vermutlich nur kein Sterbedatum. */
    public static final int MAX_PLAUSIBLE_AGE = 110;
    /** So viele Tage vorher wird ein bevorstehender Geburtstag angezeigt. */
    public static final int BIRTHDAY_LEAD_DAYS = 14;
    /** Bei Verstorbenen nur am Vortag und am Geburtstag selbst. */
    public static final int BIRTHDAY_LEAD_DAYS_DECEASED = 1;

    private static final List<String> MONTHS = List.of(
            "JAN", "FEB", "MAR", "APR", "MAY", "JUN", "JUL", "AUG", "SEP", "OCT", "NOV", "DEC");

    /** Wie genau das Alter bekannt ist. */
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

    /** Geschätztes Alter bei ungefähren Daten (Mitte des möglichen Bereichs, aufgerundet). */
    public int estimate() {
        return (min + max + 1) / 2;
    }

    public static Optional<Age> of(Person person, LocalDate today) {
        return of(date(person.getBirth()), person.isDeceased(), date(person.getDeath()), today);
    }

    /**
     * @param birth    Geburtsdatum im GEDCOM-Format, oder {@code null}
     * @param deceased ob die Person verstorben ist (auch ohne Sterbedatum)
     * @param death    Sterbedatum im GEDCOM-Format, oder {@code null}
     * @return das Alter, oder leer, wenn es sich nicht sinnvoll angeben lässt (kein Geburtsdatum,
     *         verstorben ohne Sterbedatum, Daten widersprüchlich, angeblich Lebende über
     *         {@link #MAX_PLAUSIBLE_AGE} Jahre)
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
     * Tage bis zum nächsten Geburtstag (0 = heute), wenn er nah genug ist: bei Lebenden höchstens
     * {@link #BIRTHDAY_LEAD_DAYS} Tage, bei Verstorbenen nur Vortag und Geburtstag
     * ({@link #BIRTHDAY_LEAD_DAYS_DECEASED}). Nur bei genau bekanntem Geburtstag; am 29. Februar
     * Geborene feiern in Nicht-Schaltjahren am 28. Februar.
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
        LocalDate next = day.atYear(today.getYear()); // 29.02. wird in Nicht-Schaltjahren zum 28.02.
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

    // --- GEDCOM-Datum als Zeitraum -----------------------------------------------------

    /**
     * Frühester und spätester möglicher Tag eines GEDCOM-Datums; {@code null} = offen
     * (z. B. bei „vor 1920“ gibt es keinen frühesten Tag).
     */
    private record Span(LocalDate earliest, LocalDate latest, boolean approx) {

        static Span exact(LocalDate day) {
            return new Span(day, day, false);
        }

        /** @return der Zeitraum, oder {@code null}, wenn kein Datum erkennbar ist */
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

        /** Einfaches Datum: {@code [[Tag] Monat] Jahr}. */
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
                return null; // z. B. 31 FEB
            }
        }
    }
}
