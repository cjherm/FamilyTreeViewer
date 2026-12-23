package cjherm.familytreeviewer.ui.export;

import cjherm.familytreeviewer.texts.Texts;
import cjherm.familytreeviewer.ui.format.GedcomDateFormatter;

import java.time.YearMonth;
import java.util.List;
import java.util.stream.IntStream;

/** The months a printed calendar covers: a whole year, three quarters, half a year or a quarter (user's wish 2026-12-23). */
enum CalendarPeriod {
    YEAR(1, 12), THREE_QUARTERS_1(1, 9), THREE_QUARTERS_2(4, 9), HALF_1(1, 6), HALF_2(7, 6),
    QUARTER_1(1, 3), QUARTER_2(4, 3), QUARTER_3(7, 3), QUARTER_4(10, 3);

    private final int first;
    private final int length;

    CalendarPeriod(int first, int length) {
        this.first = first;
        this.length = length;
    }

    List<YearMonth> months(int year) {
        return IntStream.range(first, first + length).mapToObj(month -> YearMonth.of(year, month)).toList();
    }

    /** E.g. "Whole year" or "Quarter 2 (April–June)". */
    String label() {
        int number = (first - 1) / length + 1;
        String from = GedcomDateFormatter.monthName(first);
        String to = GedcomDateFormatter.monthName(first + length - 1);
        return switch (length) {
            case 12 -> Texts.get("pdf.year");
            case 9 -> Texts.get("pdf.threeQuarters", from, to);
            case 6 -> Texts.get("pdf.halfYear", number, from, to);
            default -> Texts.get("pdf.quarter", number, from, to);
        };
    }

    /** For the file name, the same in every language: "2027" or "2027-04–06". */
    String fileLabel(int year) {
        return length == 12 ? String.valueOf(year)
                : String.format(java.util.Locale.ROOT, "%d-%02d–%02d", year, first, first + length - 1);
    }
}
