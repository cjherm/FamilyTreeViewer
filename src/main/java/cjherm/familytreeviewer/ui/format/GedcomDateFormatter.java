package cjherm.familytreeviewer.ui.format;


import cjherm.familytreeviewer.texts.Texts;

import java.time.DateTimeException;
import java.time.LocalDate;
import java.util.regex.Pattern;
import java.util.regex.Matcher;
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

    /** GEDCOM qualifiers that are shown as a word before the date ({@code INT} is left out). */
    private static final List<String> QUALIFIERS = List.of("ABT", "CAL", "EST", "BEF", "AFT", "FROM", "TO", "INT");

    private GedcomDateFormatter() {
    }

    /** The month names of the UI language (read from the texts each time, so nothing is cached per language). */
    private static List<String> monthNames() {
        return List.of(Texts.get("date.months").split(","));
    }

    /** Name of the month (1 = January) in the UI language, standing alone, e.g. in "June 1950". */
    public static String monthName(int month) {
        return monthNames().get(month - 1);
    }

    /**
     * Name of the month (1 = January) after a day number, e.g. in "29 June"; some languages use another case
     * there (Polish "29 czerwca", but "czerwiec 1950").
     */
    public static String monthNameAfterDay(int month) {
        return List.of(Texts.get("date.monthsAfterDay").split(",")).get(month - 1);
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
                        return Texts.get("date.monthYear", monthNames().get(month), parts.get(1));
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
     * Converts input such as {@code 14.03.1920}, {@code March 1950}, {@code about 1980},
     * {@code between 1900 and 1910} (words of the UI language) to GEDCOM format. Unrecognised input is returned
     * unchanged (trimmed), empty input as {@code null}.
     */
    public static String toGedcom(String input) {
        if (input == null || input.isBlank()) {
            return null;
        }
        String text = input.trim().replaceAll("\\s+", " ");
        String lower = text.toLowerCase();

        String between = word("date.input.between");
        String and = " " + word("date.input.and") + " ";
        if (lower.startsWith(between + " ") && lower.contains(and)) {
            int at = lower.indexOf(and);
            return "BET " + simpleToGedcom(text.substring(between.length() + 1, at)) + " AND "
                    + simpleToGedcom(text.substring(at + and.length()));
        }
        String from = word("date.input.from");
        String to = " " + word("date.input.to") + " ";
        if (lower.startsWith(from + " ") && lower.contains(to)) {
            int at = lower.indexOf(to);
            return "FROM " + simpleToGedcom(text.substring(from.length() + 1, at)) + " TO "
                    + simpleToGedcom(text.substring(at + to.length()));
        }
        int space = lower.indexOf(' ');
        Map<String, String> prefixes = inputPrefixes();
        if (space > 0 && prefixes.containsKey(lower.substring(0, space))) {
            return prefixes.get(lower.substring(0, space)) + " " + simpleToGedcom(text.substring(space + 1));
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
        // month name and year, optionally with a day: "March 1950" / "14. March 1950" (month names of the UI language)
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

    /** Month (0 = January) of a month name of the UI language, also in its form after a day (Polish "marca"). */
    private static int monthNameIndex(String token) {
        for (String key : List.of("date.months", "date.monthsAfterDay")) {
            List<String> monthNames = List.of(Texts.get(key).split(","));
            for (int i = 0; i < monthNames.size(); i++) {
                if (monthNames.get(i).trim().equalsIgnoreCase(token)) {
                    return i;
                }
            }
        }
        return -1;
    }

    private static final Pattern RANGE = Pattern.compile("(BET|FROM) (.+) (AND|TO) (.+)");
    private static final Pattern QUALIFIED = Pattern.compile("(ABT|CAL|EST|BEF|AFT|FROM|TO|INT) (.+)");
    private static final Pattern SIMPLE = Pattern.compile("(?:(\\d{1,2}) )?(?:([A-Z]{3}) )?(\\d{3,4})");

    /**
     * Whether the input can be stored as a date (user's rule 2026-12-18): a year ({@code 2022}), month and year
     * ({@code March 2022}, {@code 03.2022}) or a whole date ({@code 03.03.2022}, {@code 3 March 2022}), each also
     * with the date words of the UI language ("about 1950", "between 1900 and 1910"); the day must exist. Empty
     * input is valid (no date).
     */
    public static boolean isValidInput(String input) {
        if (input == null || input.isBlank()) {
            return true;
        }
        String gedcom = toGedcom(input).toUpperCase(Locale.ROOT);
        Matcher range = RANGE.matcher(gedcom);
        if (range.matches()) {
            boolean pair = range.group(1).equals("BET") == range.group(3).equals("AND");
            return pair && isValidSimple(range.group(2)) && isValidSimple(range.group(4));
        }
        Matcher qualified = QUALIFIED.matcher(gedcom);
        return qualified.matches() ? isValidSimple(qualified.group(2)) : isValidSimple(gedcom);
    }

    /**
     * Whether a valid input (see {@link #isValidInput}) names a day after {@code today} (user's rule 2026-12-21):
     * every date in it counts, also after "before"/"after" and both ends of a range, each with its earliest day
     * ({@code December 2026} is the 1st of December, {@code 2027} the 1st of January). So the current year or month
     * is accepted, {@code before 2030} or {@code between 2020 and 2030} is not.
     */
    public static boolean isInFuture(String input, LocalDate today) {
        if (input == null || input.isBlank()) {
            return false;
        }
        String gedcom = toGedcom(input).toUpperCase(Locale.ROOT);
        Matcher range = RANGE.matcher(gedcom);
        if (range.matches()) {
            return isAfter(range.group(2), today) || isAfter(range.group(4), today);
        }
        Matcher qualified = QUALIFIED.matcher(gedcom);
        return isAfter(qualified.matches() ? qualified.group(2) : gedcom, today);
    }

    /** Whether the earliest day of a simple GEDCOM date ({@code 3 MAR 2022}, {@code MAR 2022}, {@code 2022}) is after {@code today}. */
    private static boolean isAfter(String date, LocalDate today) {
        Matcher m = SIMPLE.matcher(date.trim());
        if (!m.matches()) {
            return false;
        }
        int year = Integer.parseInt(m.group(3));
        int month = m.group(2) == null ? 1 : MONTHS.indexOf(m.group(2)) + 1;
        int day = m.group(1) == null ? 1 : Integer.parseInt(m.group(1));
        try {
            return LocalDate.of(year, Math.max(month, 1), day).isAfter(today);
        } catch (DateTimeException e) {
            return false; // not a date: isValidInput reports it
        }
    }

    private static boolean isValidSimple(String date) {
        Matcher m = SIMPLE.matcher(date.trim());
        if (!m.matches()) {
            return false;
        }
        int year = Integer.parseInt(m.group(3));
        if (m.group(2) == null) {
            return m.group(1) == null; // a day needs a month
        }
        int month = MONTHS.indexOf(m.group(2)) + 1;
        if (month == 0) {
            return false;
        }
        if (m.group(1) == null) {
            return true;
        }
        try {
            LocalDate.of(year, month, Integer.parseInt(m.group(1)));
            return true;
        } catch (DateTimeException e) {
            return false; // e.g. 31 February
        }
    }

    private static int monthIndex(String token) {
        return MONTHS.indexOf(token.toUpperCase());
    }
}
