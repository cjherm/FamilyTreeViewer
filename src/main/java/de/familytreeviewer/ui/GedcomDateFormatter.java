package de.familytreeviewer.ui;

import java.util.Arrays;
import java.util.List;
import java.util.Map;

/**
 * Wandelt GEDCOM-Datumsangaben in deutsche Schreibweise um,
 * z. B. {@code 14 MAR 1920} → {@code 14.03.1920}, {@code ABT 1980} → {@code ca. 1980}.
 * Nicht erkannte Angaben werden unverändert zurückgegeben.
 */
public final class GedcomDateFormatter {

    private static final List<String> MONTHS = List.of(
            "JAN", "FEB", "MAR", "APR", "MAY", "JUN", "JUL", "AUG", "SEP", "OCT", "NOV", "DEC");
    private static final List<String> MONTH_NAMES = List.of(
            "Januar", "Februar", "März", "April", "Mai", "Juni",
            "Juli", "August", "September", "Oktober", "November", "Dezember");

    private static final Map<String, String> PREFIXES = Map.of(
            "ABT", "ca.",
            "CAL", "errechnet",
            "EST", "geschätzt",
            "BEF", "vor",
            "AFT", "nach",
            "FROM", "ab",
            "TO", "bis",
            "INT", "");

    private GedcomDateFormatter() {
    }

    public static String format(String gedcomDate) {
        if (gedcomDate == null || gedcomDate.isBlank()) {
            return "";
        }
        String date = gedcomDate.trim().replaceAll("\\s+", " ");
        String upper = date.toUpperCase();

        if (upper.startsWith("BET ") && upper.contains(" AND ")) {
            int and = upper.indexOf(" AND ");
            return "zwischen " + formatSimple(date.substring(4, and)) + " und " + formatSimple(date.substring(and + 5));
        }
        if (upper.startsWith("FROM ") && upper.contains(" TO ")) {
            int to = upper.indexOf(" TO ");
            return "von " + formatSimple(date.substring(5, to)) + " bis " + formatSimple(date.substring(to + 4));
        }

        int space = upper.indexOf(' ');
        if (space > 0 && PREFIXES.containsKey(upper.substring(0, space))) {
            String prefix = PREFIXES.get(upper.substring(0, space));
            String rest = formatSimple(date.substring(space + 1));
            return prefix.isEmpty() ? rest : prefix + " " + rest;
        }
        return formatSimple(date);
    }

    private static String formatSimple(String date) {
        List<String> parts = Arrays.asList(date.trim().split(" "));
        try {
            switch (parts.size()) {
                case 3 -> {
                    int day = Integer.parseInt(parts.get(0));
                    int month = monthIndex(parts.get(1));
                    if (month >= 0) {
                        return String.format("%02d.%02d.%s", day, month + 1, parts.get(2));
                    }
                }
                case 2 -> {
                    int month = monthIndex(parts.get(0));
                    if (month >= 0) {
                        return MONTH_NAMES.get(month) + " " + parts.get(1);
                    }
                }
                case 1 -> {
                    return parts.get(0);
                }
                default -> {
                }
            }
        } catch (NumberFormatException ignored) {
            // Unbekanntes Format: Originaltext anzeigen
        }
        return date.trim();
    }

    private static int monthIndex(String token) {
        return MONTHS.indexOf(token.toUpperCase());
    }
}
