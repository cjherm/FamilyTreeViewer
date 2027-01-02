package cjherm.familytreeviewer.ui.export;

import cjherm.familytreeviewer.model.Portrait;
import cjherm.familytreeviewer.texts.Texts;
import cjherm.familytreeviewer.ui.export.PdfCanvas.Font;
import cjherm.familytreeviewer.ui.format.GedcomDateFormatter;

import java.awt.image.BufferedImage;
import java.io.IOException;
import java.time.LocalDate;
import java.time.format.DateTimeFormatter;
import java.util.List;
import java.util.Locale;

/** Draws a {@link PersonSheet} on A4 pages (portrait format); long texts continue on further pages. */
final class PersonPdf {

    private static final double MARGIN = 56;
    private static final double RIGHT = PdfCanvas.A4_SHORT - MARGIN;
    /** Nothing but the footer is below this. */
    private static final double BOTTOM = PdfCanvas.A4_LONG - 64;
    private static final double FOOTER = PdfCanvas.A4_LONG - 36;
    /** 35 × 45 mm like a passport photo. */
    private static final double PORTRAIT_HEIGHT = 45 / 25.4 * 72;
    private static final double PORTRAIT_WIDTH = PORTRAIT_HEIGHT * Portrait.ASPECT;

    private static final double NAME_SIZE = 28;
    private static final double SUBTITLE_SIZE = 12;
    private static final double LIFE_TEXT_SIZE = 12;
    private static final double LIFE_TEXT_LEADING = 17;
    private static final double TITLE_SIZE = 17;
    private static final double TEXT_SIZE = 11;
    private static final double LEADING = 15;
    private static final double LABEL_WIDTH = 125;
    private static final double LABEL_GAP = 12;

    private final PdfCanvas canvas;
    /** Lower edge of what has been drawn on the page. */
    private double y;

    private PersonPdf(PdfCanvas canvas) {
        this.canvas = canvas;
    }

    /** @param portrait the cut out portrait, or {@code null} */
    static byte[] create(PersonSheet sheet, BufferedImage portrait, LocalDate today) throws IOException {
        try (PdfCanvas canvas = new PdfCanvas(sheet.name())) {
            PersonPdf pdf = new PersonPdf(canvas);
            pdf.newPage();
            pdf.head(sheet, portrait);
            pdf.lifeText(sheet.lifeText());
            for (PersonSheet.Section section : sheet.sections()) {
                pdf.section(section);
            }
            pdf.footers(sheet.name(), today);
            return canvas.toBytes();
        }
    }

    private void newPage() throws IOException {
        canvas.newPage(PdfCanvas.A4_SHORT, PdfCanvas.A4_LONG);
        y = MARGIN;
    }

    /** Portrait on the left, name and years next to it, a green line below. */
    private void head(PersonSheet sheet, BufferedImage portrait) throws IOException {
        double x = portrait == null ? MARGIN : MARGIN + PORTRAIT_WIDTH + 24;
        List<String> name = canvas.wrap(sheet.name(), Font.TITLE, NAME_SIZE, RIGHT - x);
        List<String> subtitle = sheet.subtitle().isEmpty() ? List.of()
                : canvas.wrap(sheet.subtitle(), Font.TEXT, SUBTITLE_SIZE, RIGHT - x);
        double height = name.size() * NAME_SIZE * 1.1 + (subtitle.isEmpty() ? 0 : 6 + subtitle.size() * 16);
        double top = y;
        if (portrait != null) {
            canvas.oval(portrait, MARGIN, top, PORTRAIT_WIDTH, PORTRAIT_HEIGHT);
            y = top + Math.max(0, (PORTRAIT_HEIGHT - height) / 2);
        }
        for (String line : name) {
            canvas.text(line, Font.TITLE, NAME_SIZE, PdfCanvas.GREEN, x, y + NAME_SIZE * 0.85);
            y += NAME_SIZE * 1.1;
        }
        y += 6;
        for (String line : subtitle) {
            canvas.text(line, Font.TEXT, SUBTITLE_SIZE, PdfCanvas.MUTED, x, y + SUBTITLE_SIZE * 0.85);
            y += 16;
        }
        y = Math.max(y, portrait == null ? 0 : top + PORTRAIT_HEIGHT) + 12;
        canvas.line(MARGIN, y, RIGHT, y, 1.2, PdfCanvas.GREEN);
    }

    /** The text about the life over the whole width, below the head. */
    private void lifeText(String text) throws IOException {
        if (text.isEmpty()) {
            return;
        }
        y += 14;
        for (String line : canvas.wrap(text, Font.TEXT, LIFE_TEXT_SIZE, RIGHT - MARGIN)) {
            if (y + LIFE_TEXT_LEADING > BOTTOM) {
                newPage();
            }
            canvas.text(line, Font.TEXT, LIFE_TEXT_SIZE, PdfCanvas.INK, MARGIN, y + LIFE_TEXT_SIZE);
            y += LIFE_TEXT_LEADING;
        }
    }

    private void section(PersonSheet.Section section) throws IOException {
        if (y + 20 + TITLE_SIZE + 12 + 2 * LEADING > BOTTOM) {
            newPage(); // the title never stands alone at the bottom
        } else {
            y += 20;
        }
        canvas.text(section.title(), Font.TITLE, TITLE_SIZE, PdfCanvas.GREEN, MARGIN, y + TITLE_SIZE * 0.85);
        y += TITLE_SIZE + 4;
        canvas.line(MARGIN, y, RIGHT, y, 0.5, PdfCanvas.RULE);
        y += 6;
        for (PersonSheet.Row row : section.rows()) {
            row(row);
        }
    }

    private void row(PersonSheet.Row row) throws IOException {
        if (row.gap()) {
            y += 8;
        }
        List<String> label = row.label() == null ? List.of()
                : canvas.wrap(Texts.get("common.label", row.label()), Font.TEXT, TEXT_SIZE, LABEL_WIDTH);
        double x = row.label() == null ? MARGIN : MARGIN + LABEL_WIDTH + LABEL_GAP;
        List<String> value = canvas.wrap(String.join("\n", row.lines()), Font.TEXT, TEXT_SIZE, RIGHT - x);
        for (int i = 0; i < Math.max(label.size(), value.size()); i++) {
            if (y + LEADING > BOTTOM) {
                newPage();
            }
            double baseline = y + TEXT_SIZE;
            if (i < label.size()) {
                canvas.text(label.get(i), Font.TEXT, TEXT_SIZE, PdfCanvas.MUTED, MARGIN, baseline);
            }
            if (i < value.size()) {
                canvas.text(value.get(i), Font.TEXT, TEXT_SIZE, PdfCanvas.INK, x, baseline);
            }
            y += LEADING;
        }
        y += 2;
    }

    /** Name and date on the left (the age is only right on that day), the page number on the right. */
    private void footers(String name, LocalDate today) throws IOException {
        String date = GedcomDateFormatter.format(DateTimeFormatter.ofPattern("d MMM uuuu", Locale.ENGLISH).format(today)
                .toUpperCase(Locale.ROOT));
        int pages = canvas.pageCount();
        for (int i = 0; i < pages; i++) {
            canvas.reopenPage(i);
            String number = (i + 1) + " / " + pages;
            String text = Texts.get("pdf.footer", name, date);
            double width = RIGHT - MARGIN - 50;
            canvas.text(canvas.wrap(text, Font.TEXT, 9, width).get(0), Font.TEXT, 9, PdfCanvas.MUTED, MARGIN, FOOTER);
            canvas.textRight(number, Font.TEXT, 9, PdfCanvas.MUTED, RIGHT, FOOTER);
        }
    }
}
