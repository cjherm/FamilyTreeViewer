package de.familytreeviewer.model;

import java.time.LocalDate;
import java.time.MonthDay;
import java.util.List;
import java.util.Set;

/** Hilfsfunktionen zum Vergleichen von GEDCOM-Datumsangaben. */
public final class GedcomDate {

    private static final List<String> MONTHS = List.of(
            "JAN", "FEB", "MAR", "APR", "MAY", "JUN", "JUL", "AUG", "SEP", "OCT", "NOV", "DEC");
    private static final Set<String> QUALIFIERS = Set.of(
            "ABT", "CAL", "EST", "BEF", "AFT", "FROM", "TO", "BET", "INT");

    private GedcomDate() {
    }

    /** Vollständiges Datum im GEDCOM-Stil, z. B. {@code 10 DEC 2026}. */
    public static String format(LocalDate date) {
        return formatDayMonth(MonthDay.from(date)) + " " + date.getYear();
    }

    /** Tag und Monat ohne Jahr im GEDCOM-Stil, z. B. {@code 29 JUN} (für Namenstage). */
    public static String formatDayMonth(MonthDay day) {
        return day.getDayOfMonth() + " " + MONTHS.get(day.getMonthValue() - 1);
    }

    /** Liest {@code 29 JUN}; {@code null}, wenn der Text kein gültiger Tag ist. */
    public static MonthDay parseDayMonth(String text) {
        if (text == null) {
            return null;
        }
        String[] parts = text.trim().toUpperCase().split("\\s+");
        if (parts.length != 2 || !parts[0].matches("\\d{1,2}") || !MONTHS.contains(parts[1])) {
            return null;
        }
        try {
            return MonthDay.of(MONTHS.indexOf(parts[1]) + 1, Integer.parseInt(parts[0]));
        } catch (java.time.DateTimeException e) {
            return null;
        }
    }

    /**
     * Der Tag eines GEDCOM-Datums, wenn er genau bekannt ist (z. B. {@code 14 MAR 1920});
     * {@code null} bei ungenauen Angaben wie {@code 1920}, {@code MAR 1920}, {@code ABT …},
     * {@code BEF …} oder Zeiträumen.
     */
    public static LocalDate exactDay(String gedcomDate) {
        Age.Span span = Age.Span.parse(gedcomDate);
        if (span == null || span.approx() || span.earliest() == null || !span.earliest().equals(span.latest())) {
            return null;
        }
        return span.earliest();
    }

    /**
     * Sortierschlüssel JJJJMMTT; fehlender Monat oder Tag zählt als 0.
     * Bei Zeiträumen ({@code BET … AND …}, {@code FROM … TO …}) zählt das erste Datum,
     * Zusätze wie {@code ABT} werden ignoriert.
     *
     * @return der Schlüssel, oder {@code null}, wenn kein Jahr erkennbar ist
     */
    public static Integer sortKey(String gedcomDate) {
        if (gedcomDate == null || gedcomDate.isBlank()) {
            return null;
        }
        int day = 0;
        int month = 0;
        for (String token : gedcomDate.trim().toUpperCase().split("\\s+")) {
            if (token.equals("AND") || (token.equals("TO") && (day > 0 || month > 0))) {
                break;
            }
            if (QUALIFIERS.contains(token)) {
                continue;
            }
            int monthIndex = MONTHS.indexOf(token);
            if (monthIndex >= 0) {
                month = monthIndex + 1;
            } else if (token.matches("\\d{1,2}") && month == 0) {
                day = Integer.parseInt(token);
            } else if (token.matches("\\d{3,4}")) {
                return Integer.parseInt(token) * 10000 + month * 100 + day;
            }
        }
        return null;
    }
}
