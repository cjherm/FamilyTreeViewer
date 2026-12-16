package cjherm.familytreeviewer.ui.format;


import cjherm.familytreeviewer.texts.Texts;

import java.util.Arrays;
import java.util.HashMap;
import java.util.List;
import java.util.Locale;
import java.util.Map;

/**
 * Converts GEDCOM dates to the notation of the UI language (month names and words such as
 * "ca." come from {@link Texts}), e.g. {@code 14 MAR 1920} → {@code 14.03.1920},
 * {@code ABT 1980} → {@code ca. 1980}. Unrecognised values are returned unchanged.
 * <p>
 * {@link #toGedcom(String)} converts user input in the opposite direction.
 */
public final class GedcomDateFormatter {

    private static final List<String> MONTHS = List.of(
            "JAN", "FEB", "MAR", "APR", "MAY", "JUN", "JUL", "AUG", "SEP", "OCT", "NOV", "DEC");
    private static final List<String> MONTH_NAMES = List.of(Texts.get("date.months").split(","));

    /** GEDCOM qualifiers that are shown as a word before the date ({@code INT} is left out). */
    private static final List<String> QUALIFIERS = List.of("ABT", "CAL", "EST", "BEF", "AFT", "FROM", "TO", "INT");

    private GedcomDateFormatter() {
    }

    /** Name of the month (1 = January) in the UI language. */
    public static String monthName(int month) {
        return MONTH_NAMES.get(month - 1);
    }

    public static String format(String gedcomDate) {
        if (gedcomDate == null || gedcomDate.isBlank()) {
            return "";
        }
        String date = gedcomDate.trim().replaceAll("\\s+", " ");
        String upper = date.toUpperCase();

        if (upper.startsWith("BET ") && upper.contains(" AND ")) {
            int and = upper.indexOf(" AND ");
            return Texts.get("date.between", formatSimple(date.substring(4, and)), formatSimple(date.substring(and + 5)));
        }
        if (upper.startsWith("FROM ") && upper.contains(" TO ")) {
            int to = upper.indexOf(" TO ");
            return Texts.get("date.fromTo", formatSimple(date.substring(5, to)), formatSimple(date.substring(to + 4)));
        }

        int space = upper.indexOf(' ');
        if (space > 0 && QUALIFIERS.contains(upper.substring(0, space))) {
            String qualifier = upper.substring(0, space);
            String rest = formatSimple(date.substring(space + 1));
            return qualifier.equals("INT") ? rest : Texts.get("date.qualifier." + qualifier, rest);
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
                        return Texts.get("date.exact", String.format("%02d", day), String.format("%02d", month + 1),
                                parts.get(2));
                    }
                }
                case 2 -> {
                    int month = monthIndex(parts.get(0));
                    if (month >= 0) {
                        return Texts.get("date.monthYear", MONTH_NAMES.get(month), parts.get(1));
                    }
                }
                case 1 -> {
                    return parts.get(0);
                }
                default -> {
                }
            }
        } catch (NumberFormatException ignored) {
            // unknown format: show the original text
        }
        return date.trim();
    }

    // --- Input → GEDCOM -------------------------------------------------

    /** Words typed before a date (lower case) → GEDCOM qualifier; several words per qualifier. */
    private static final Map<String, String> INPUT_PREFIXES = inputPrefixes();

    private static final String BETWEEN = word("date.input.between");
    private static final String AND = word("date.input.and");
    private static final String FROM = word("date.input.from");
    private static final String TO = word("date.input.to");

    private static Map<String, String> inputPrefixes() {
        Map<String, String> prefixes = new HashMap<>();
        for (String qualifier : List.of("ABT", "CAL", "EST", "BEF", "AFT", "FROM", "TO")) {
            for (String word : Texts.get("date.input." + qualifier).split(",")) {
                prefixes.put(word.trim().toLowerCase(Locale.ROOT), qualifier);
            }
        }
        return Map.copyOf(prefixes);
    }

    private static String word(String key) {
        return Texts.get(key).trim().toLowerCase(Locale.ROOT);
    }

    /**
     * Converts input such as {@code 14.03.1920}, {@code März 1950}, {@code ca. 1980},
     * {@code zwischen 1900 und 1910} to GEDCOM format. Unrecognised input is returned
     * unchanged (trimmed), empty input as {@code null}.
     */
    public static String toGedcom(String input) {
        if (input == null || input.isBlank()) {
            return null;
        }
        String text = input.trim().replaceAll("\\s+", " ");
        String lower = text.toLowerCase();

        String and = " " + AND + " ";
        if (lower.startsWith(BETWEEN + " ") && lower.contains(and)) {
            int at = lower.indexOf(and);
            return "BET " + simpleToGedcom(text.substring(BETWEEN.length() + 1, at)) + " AND "
                    + simpleToGedcom(text.substring(at + and.length()));
        }
        String to = " " + TO + " ";
        if (lower.startsWith(FROM + " ") && lower.contains(to)) {
            int at = lower.indexOf(to);
            return "FROM " + simpleToGedcom(text.substring(FROM.length() + 1, at)) + " TO "
                    + simpleToGedcom(text.substring(at + to.length()));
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
        // month name and year, optionally with a day: "März 1950" / "14. März 1950" (German input)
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
        // already GEDCOM (14 MAR 1920) or year only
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
