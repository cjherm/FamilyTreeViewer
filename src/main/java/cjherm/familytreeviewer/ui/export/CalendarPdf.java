package cjherm.familytreeviewer.ui.export;

import cjherm.familytreeviewer.model.Anniversary;
import cjherm.familytreeviewer.texts.Texts;
import cjherm.familytreeviewer.ui.export.PdfCanvas.Font;
import cjherm.familytreeviewer.ui.format.GedcomDateFormatter;
import cjherm.familytreeviewer.ui.format.PersonFormat;

import java.io.IOException;
import java.time.LocalDate;
import java.time.YearMonth;
import java.util.Arrays;
import java.util.List;

/**
 * Draws a calendar on one A4 page in landscape format (user's wish 2026-12-23): a column per month, a row per day.
 * The text is as large as fits; days with many entries get higher rows. Only if it would become too small to read,
 * the months are divided over several pages, so no entry is ever left out.
 */
final class CalendarPdf {

    /** A month and its entries. */
    record Month(YearMonth month, List<Anniversary> entries) {
        List<Anniversary> on(int day) {
            return entries.stream().filter(a -> a.date().getDayOfMonth() == day).toList();
        }
    }

    private static final int DAYS = 31;
    private static final double MARGIN = 24;
    private static final double WIDTH = PdfCanvas.A4_LONG - 2 * MARGIN;
    private static final double GRID_TOP = 76;
    private static final double GRID_HEIGHT = PdfCanvas.A4_SHORT - MARGIN - GRID_TOP;
    private static final double PADDING = 2.5;

    private static final double LARGEST_TEXT = 10;
    /** Down to this size names are not broken inside a word. */
    private static final double WHOLE_WORDS = 5.5;
    private static final double SMALLEST_TEXT = 4.5;
    private static final double TEXT_STEP = 0.25;
    private static final double DAY_SIZE = 7.5;
    private static final double WEEKDAY_SIZE = 5.5;

    private final PdfCanvas canvas;
    private final String[] weekdays = Texts.get("calendar.weekdays").split(",");
    /** Width of the day number and of the weekday in front of the entries. */
    private final double numberWidth;
    private final double gutter;

    private CalendarPdf(PdfCanvas canvas) throws IOException {
        this.canvas = canvas;
        double weekdayWidth = 0;
        for (String weekday : weekdays) {
            weekdayWidth = Math.max(weekdayWidth, canvas.width(weekday, Font.TEXT, WEEKDAY_SIZE));
        }
        numberWidth = canvas.width("30", Font.BOLD, DAY_SIZE);
        gutter = PADDING + numberWidth + 1.5 + weekdayWidth + 2.5;
    }

    static byte[] create(String title, List<Month> months) throws IOException {
        try (PdfCanvas canvas = new PdfCanvas(title)) {
            new CalendarPdf(canvas).pages(months);
            return canvas.toBytes();
        }
    }

    /** One page if the entries can be read there, otherwise two halves (a single month always gets one page). */
    private void pages(List<Month> months) throws IOException {
        double size = LARGEST_TEXT;
        while (!fits(months, size) && (size > SMALLEST_TEXT || months.size() == 1) && size > 1) {
            size -= TEXT_STEP;
        }
        if (size <= SMALLEST_TEXT && months.size() > 1 && !fits(months, size)) {
            int middle = (months.size() + 1) / 2;
            pages(months.subList(0, middle));
            pages(months.subList(middle, months.size()));
            return;
        }
        page(months, size);
    }

    private boolean fits(List<Month> months, double size) throws IOException {
        if (size >= WHOLE_WORDS) {
            double width = textWidth(months);
            for (Month month : months) {
                for (Anniversary entry : month.entries()) {
                    for (String word : PersonFormat.anniversaryShort(entry).split(" ")) {
                        if (canvas.width(word, Font.TEXT, size) > width) {
                            return false;
                        }
                    }
                }
            }
        }
        return Arrays.stream(heights(months, size)).sum() <= GRID_HEIGHT;
    }

    private void page(List<Month> months, double size) throws IOException {
        canvas.newPage(PdfCanvas.A4_LONG, PdfCanvas.A4_SHORT);
        double column = WIDTH / months.size();
        canvas.text(title(months), Font.TITLE, 26, PdfCanvas.GREEN, MARGIN, 46);
        double[] heights = heights(months, size);
        grow(heights, GRID_HEIGHT);

        for (int i = 0; i < months.size(); i++) {
            String name = GedcomDateFormatter.monthName(months.get(i).month().getMonthValue());
            double nameSize = 10;
            while (canvas.width(name, Font.BOLD, nameSize) > column - 2 * PADDING && nameSize > 4) {
                nameSize -= 0.5;
            }
            canvas.text(name, Font.BOLD, nameSize, PdfCanvas.GREEN, MARGIN + i * column + PADDING, GRID_TOP - 5);
        }
        double y = GRID_TOP;
        for (int day = 1; day <= DAYS; day++) {
            for (int i = 0; i < months.size(); i++) {
                day(months.get(i), day, MARGIN + i * column, y, column, heights[day - 1], size);
            }
            canvas.line(MARGIN, y, MARGIN + WIDTH, y, 0.4, PdfCanvas.RULE);
            y += heights[day - 1];
        }
        canvas.line(MARGIN, y, MARGIN + WIDTH, y, 0.4, PdfCanvas.RULE);
        for (int i = 0; i <= months.size(); i++) {
            canvas.line(MARGIN + i * column, GRID_TOP, MARGIN + i * column, y, 0.8, PdfCanvas.RULE);
        }
    }

    /** "2027" for a whole year, otherwise e.g. "January–June 2027". */
    private static String title(List<Month> months) {
        YearMonth first = months.get(0).month();
        if (months.size() == 12) {
            return String.valueOf(first.getYear());
        }
        String from = GedcomDateFormatter.monthName(first.getMonthValue());
        String to = GedcomDateFormatter.monthName(months.get(months.size() - 1).month().getMonthValue());
        return Texts.get("date.monthYear", months.size() == 1 ? from : from + "–" + to, first.getYear());
    }

    private void day(Month month, int day, double x, double y, double column, double height, double size)
            throws IOException {
        if (day > month.month().lengthOfMonth()) {
            return;
        }
        LocalDate date = month.month().atDay(day);
        int weekday = date.getDayOfWeek().getValue() - 1;
        boolean weekend = weekday >= 5;
        if (weekend) {
            canvas.fill(x, y, column, height, PdfCanvas.WEEKEND);
        }
        double baseline = y + PADDING / 2 + Math.max(size, DAY_SIZE) * 0.85;
        canvas.textRight(String.valueOf(day), Font.BOLD, DAY_SIZE, weekend ? PdfCanvas.GREEN : PdfCanvas.INK,
                x + PADDING + numberWidth, baseline);
        canvas.text(weekdays[weekday], Font.TEXT, WEEKDAY_SIZE, weekend ? PdfCanvas.GREEN : PdfCanvas.MUTED,
                x + PADDING + numberWidth + 1.5, baseline);
        for (Anniversary entry : month.on(day)) {
            for (String line : lines(entry, size, column - gutter - PADDING)) {
                canvas.text(line, Font.TEXT, size, entry.person().isDeceased() ? PdfCanvas.MUTED : PdfCanvas.INK,
                        x + gutter, baseline);
                baseline += leading(size);
            }
        }
    }

    /** The height each day needs for the entries of all months. */
    private double[] heights(List<Month> months, double size) throws IOException {
        double[] heights = new double[DAYS];
        Arrays.fill(heights, DAY_SIZE + PADDING);
        double width = textWidth(months);
        for (Month month : months) {
            double[] needed = new double[DAYS];
            for (Anniversary entry : month.entries()) {
                needed[entry.date().getDayOfMonth() - 1] += lines(entry, size, width).size() * leading(size);
            }
            for (int i = 0; i < DAYS; i++) {
                // the first line stands on the line of the day number
                double extra = Math.max(0, DAY_SIZE - size) * 0.85;
                heights[i] = Math.max(heights[i], needed[i] == 0 ? 0 : needed[i] + extra + PADDING);
            }
        }
        return heights;
    }

    private double textWidth(List<Month> months) {
        return WIDTH / months.size() - gutter - PADDING;
    }

    private List<String> lines(Anniversary entry, double size, double width) throws IOException {
        return canvas.wrap(PersonFormat.anniversaryShort(entry), Font.TEXT, size, width);
    }

    private static double leading(double size) {
        return size * 1.1;
    }

    /**
     * Uses the space left over: raises the lowest rows to a common height until {@code total} is reached, so the
     * days are equally high unless one needs more.
     */
    static void grow(double[] heights, double total) {
        double[] sorted = heights.clone();
        Arrays.sort(sorted);
        double rest = total;
        for (int i = sorted.length - 1; i >= 0; i--) {
            double level = rest / (i + 1);
            if (sorted[i] <= level) {
                for (int j = 0; j < heights.length; j++) {
                    heights[j] = Math.max(heights[j], level);
                }
                return;
            }
            rest -= sorted[i];
        }
    }
}
