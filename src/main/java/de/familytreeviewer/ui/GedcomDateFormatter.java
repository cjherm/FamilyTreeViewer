package de.familytreeviewer.ui;

import java.util.Arrays;
import java.util.List;
import java.util.Map;

/**
 * Wandelt GEDCOM-Datumsangaben in deutsche Schreibweise um,
 * z. B. {@code 14 MAR 1920} → {@code 14.03.1920}, {@code ABT 1980} → {@code ca. 1980}.
 * Nicht erkannte Angaben werden unverändert zurückgegeben.
 * <p>
 * {@link #toGedcom(String)} wandelt in umgekehrter Richtung Benutzereingaben zurück.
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

    // --- Eingabe → GEDCOM -------------------------------------------------

    private static final Map<String, String> INPUT_PREFIXES = Map.of(
            "ca.", "ABT", "ca", "ABT", "um", "ABT",
            "errechnet", "CAL",
            "geschätzt", "EST",
            "vor", "BEF",
            "nach", "AFT",
            "ab", "FROM",
            "bis", "TO");

    /**
     * Wandelt eine Eingabe wie {@code 14.03.1920}, {@code März 1950}, {@code ca. 1980},
     * {@code zwischen 1900 und 1910} in das GEDCOM-Format um. Nicht erkannte Eingaben
     * werden unverändert (getrimmt) zurückgegeben, leere als {@code null}.
     */
    public static String toGedcom(String input) {
        if (input == null || input.isBlank()) {
            return null;
        }
        String text = input.trim().replaceAll("\\s+", " ");
        String lower = text.toLowerCase();

        if (lower.startsWith("zwischen ") && lower.contains(" und ")) {
            int and = lower.indexOf(" und ");
            return "BET " + simpleToGedcom(text.substring(9, and)) + " AND " + simpleToGedcom(text.substring(and + 5));
        }
        if (lower.startsWith("von ") && lower.contains(" bis ")) {
            int to = lower.indexOf(" bis ");
            return "FROM " + simpleToGedcom(text.substring(4, to)) + " TO " + simpleToGedcom(text.substring(to + 5));
        }
        int space = lower.indexOf(' ');
        if (space > 0 && INPUT_PREFIXES.containsKey(lower.substring(0, space))) {
            return INPUT_PREFIXES.get(lower.substring(0, space)) + " " + simpleToGedcom(text.substring(space + 1));
        }
        return simpleToGedcom(text);
    }

    private static String simpleToGedcom(String text) {
        String t = text.trim();
        // 14.03.1920 / 3.12.1977
        if (t.matches("\\d{1,2}\\.\\d{1,2}\\.\\d{3,4}")) {
            String[] p = t.split("\\.");
            int month = Integer.parseInt(p[1]);
            if (month >= 1 && month <= 12) {
                return Integer.parseInt(p[0]) + " " + MONTHS.get(month - 1) + " " + p[2];
            }
        }
        // 03.1920
        if (t.matches("\\d{1,2}\\.\\d{3,4}")) {
            String[] p = t.split("\\.");
            int month = Integer.parseInt(p[0]);
            if (month >= 1 && month <= 12) {
                return MONTHS.get(month - 1) + " " + p[1];
            }
        }
        // März 1950 / 14. März 1950
        String[] parts = t.split(" ");
        if (parts.length >= 2 && parts.length <= 3 && parts[parts.length - 1].matches("\\d{3,4}")) {
            int month = monthNameIndex(parts[parts.length - 2]);
            if (month >= 0) {
                String gedcom = MONTHS.get(month) + " " + parts[parts.length - 1];
                if (parts.length == 3) {
                    String day = parts[0].replace(".", "");
                    if (!day.matches("\\d{1,2}")) {
                        return t;
                    }
                    gedcom = Integer.parseInt(day) + " " + gedcom;
                }
                return gedcom;
            }
        }
        // bereits GEDCOM (14 MAR 1920) oder nur Jahr
        return t.toUpperCase().matches("(\\d{1,2} )?([A-Z]{3} )?\\d{3,4}") ? t.toUpperCase() : t;
    }

    private static int monthNameIndex(String token) {
        for (int i = 0; i < MONTH_NAMES.size(); i++) {
            if (MONTH_NAMES.get(i).equalsIgnoreCase(token)) {
                return i;
            }
        }
        return -1;
    }

    private static int monthIndex(String token) {
        return MONTHS.indexOf(token.toUpperCase());
    }
}
