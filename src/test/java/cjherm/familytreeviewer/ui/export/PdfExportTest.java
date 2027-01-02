package cjherm.familytreeviewer.ui.export;

import cjherm.familytreeviewer.TestData;
import cjherm.familytreeviewer.model.Anniversary;
import cjherm.familytreeviewer.model.Person;
import cjherm.familytreeviewer.ui.calendar.CalendarFilter;
import cjherm.familytreeviewer.ui.format.LifeText;
import org.apache.pdfbox.Loader;
import org.apache.pdfbox.pdmodel.PDDocument;
import org.apache.pdfbox.text.PDFTextStripper;
import org.junit.jupiter.api.Test;

import java.awt.image.BufferedImage;
import java.io.IOException;
import java.nio.file.Files;
import java.nio.file.Path;
import java.time.LocalDate;
import java.time.YearMonth;
import java.util.ArrayList;
import java.util.List;

import static org.junit.jupiter.api.Assertions.assertArrayEquals;
import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertFalse;
import static org.junit.jupiter.api.Assertions.assertTrue;

/** The PDFs of a person and of a calendar: what is in them, and that nothing gets lost on full pages. */
class PdfExportTest {

    private static final LocalDate TODAY = LocalDate.of(2026, 12, 23);
    /** The PDFs made here, to look at them after a layout change. */
    private static final Path SAMPLES = Path.of("build/tmp/pdf-samples");

    private final List<Person> all = List.copyOf(TestData.sampleTree().getPersons());

    private static String text(String name, byte[] pdf, int pages) throws IOException {
        Files.createDirectories(SAMPLES);
        Files.write(SAMPLES.resolve(name + ".pdf"), pdf);
        try (PDDocument document = Loader.loadPDF(pdf)) {
            assertEquals(pages, document.getNumberOfPages(), name);
            return new PDFTextStripper().getText(document);
        }
    }

    private static PersonSheet sheet(PersonSheet.Row... rows) {
        return new PersonSheet("Łucja Größe", "geb. Żółć, 1923–2008", "",
                List.of(new PersonSheet.Section("Notizen", List.of(rows))));
    }

    @Test
    void everyPersonShowsTheRowsOfThePersonPage() throws IOException {
        for (Person person : all) {
            PersonSheet sheet = PersonSheet.of(person, true, true, TODAY);
            String text = text("person-" + person.getId().replace("@", ""),
                    PersonPdf.create(sheet, null, TODAY), 1).replaceAll("\\s+", " ");
            assertTrue(text.contains(sheet.name()), text);
            assertTrue(text.contains("Stand: 23.12.2026"), text);
            assertTrue(text.contains(sheet.lifeText()), sheet.lifeText());
            for (PersonSheet.Section section : sheet.sections()) {
                assertTrue(text.contains(section.title()), section.title());
                for (PersonSheet.Row row : section.rows()) {
                    for (String line : row.lines()) {
                        assertTrue(text.contains(line.replaceAll("\\s+", " ")), line);
                    }
                }
            }
        }
    }

    @Test
    void lettersOfOtherLanguagesAndLigaturesStayReadable() throws IOException {
        BufferedImage portrait = new BufferedImage(350, 450, BufferedImage.TYPE_INT_RGB);
        String text = text("letters", PersonPdf.create(sheet(new PersonSheet.Row(null,
                "Zażółć gęślą jaźń, Größe Äpfel, Sofia Pfiffig, Анна Петрова\tTab \uD83D\uDE00.")), portrait, TODAY), 1);
        for (String expected : List.of("Łucja Größe", "Zażółć gęślą jaźń", "Größe Äpfel", "Sofia Pfiffig", "Tab")) {
            assertTrue(text.contains(expected), text);
        }
    }

    @Test
    void longNotesContinueOnFurtherPages() throws IOException {
        StringBuilder note = new StringBuilder("x".repeat(400)).append('\n');
        for (int i = 1; i <= 900; i++) {
            note.append("Wort").append(i).append(' ');
        }
        note.append("\n\n").append("Absatz\n".repeat(60)).append("ENDE");
        String text = text("long", PersonPdf.create(sheet(new PersonSheet.Row(null, note.toString())), null, TODAY), 4);
        assertTrue(text.contains("Wort1 ") && text.contains("Wort900") && text.contains("ENDE"));
        assertTrue(text.contains("1 / 4") && text.contains("4 / 4"));
    }

    @Test
    void theLifeTextCanBeSwitchedOffAndContinuesOnFurtherPages() throws IOException {
        Person person = TestData.sampleTree().getPersons().stream()
                .filter(p -> !LifeText.of(p).isEmpty()).findFirst().orElseThrow();
        assertEquals(LifeText.of(person), PersonSheet.of(person, true, true, TODAY).lifeText());
        assertEquals("", PersonSheet.of(person, true, false, TODAY).lifeText());

        String own = "Zeile\n".repeat(60) + "ENDE";
        String text = text("life", PersonPdf.create(new PersonSheet("Eva", "", own, List.of()), null, TODAY), 2);
        assertTrue(text.contains("ENDE"));
    }

    @Test
    void everyPeriodIsOnePageWithAllEntries() throws IOException {
        CalendarFilter filter = new CalendarFilter(null, true, true, true, true);
        for (CalendarPeriod period : CalendarPeriod.values()) {
            List<CalendarPdf.Month> months = period.months(2027).stream()
                    .map(m -> new CalendarPdf.Month(m, filter.entries(all, m))).toList();
            String text = text("calendar-" + period, CalendarPdf.create("Kalender", months), 1);
            long expected = months.stream().mapToLong(m -> m.entries().size()).sum();
            assertEquals(expected, text.chars().filter(c -> c == '(').count(), text);
            assertTrue(text.contains("2027"), text);
        }
    }

    @Test
    void fullCalendarsLoseNoEntry() throws IOException {
        assertEquals(122, busyYear("busy", 3, 1)); // every third day has an entry
        assertEquals(1460, busyYear("overfull", 4, 0)); // four on every day need more pages
    }

    /** A year with many entries. @param pages expected pages, 0 = more than one. @return entries found in the PDF */
    private long busyYear(String name, int amount, int pages) throws IOException {
        List<CalendarPdf.Month> months = new ArrayList<>();
        int number = 0;
        for (YearMonth month : CalendarPeriod.YEAR.months(2027)) {
            List<Anniversary> entries = new ArrayList<>();
            for (int day = 1; day <= month.lengthOfMonth(); day++) {
                int count = pages == 0 ? amount : number % amount == 0 ? 1 : 0;
                for (int i = 0; i < count; i++) {
                    entries.add(new Anniversary(all.get((number + i) % all.size()),
                            number % 2 == 0 ? Anniversary.Type.BIRTH : Anniversary.Type.DEATH, month.atDay(day), 84));
                }
                number++;
            }
            months.add(new CalendarPdf.Month(month, entries));
        }
        byte[] pdf = CalendarPdf.create("Kalender", months);
        int actual;
        try (PDDocument document = Loader.loadPDF(pdf)) {
            actual = document.getNumberOfPages();
        }
        assertTrue(pages == 0 ? actual > 1 : actual == pages, name + ": " + actual);
        return text(name, pdf, actual).chars().filter(c -> c == '(').count();
    }

    @Test
    void rowsShareTheSpaceLeftOver() {
        double[] heights = {20, 100, 30, 20};
        CalendarPdf.grow(heights, 250);
        assertArrayEquals(new double[] {50, 100, 50, 50}, heights, 0.001);
    }

    @Test
    void periodsCoverTheirMonths() {
        assertEquals(12, CalendarPeriod.YEAR.months(2027).size());
        assertEquals(YearMonth.of(2027, 7), CalendarPeriod.HALF_2.months(2027).get(0));
        assertEquals(YearMonth.of(2027, 12), CalendarPeriod.QUARTER_4.months(2027).get(2));
        assertEquals("Ganzes Jahr", CalendarPeriod.YEAR.label());
        assertEquals("2. Halbjahr (Juli–Dezember)", CalendarPeriod.HALF_2.label());
        assertEquals("3. Quartal (Juli–September)", CalendarPeriod.QUARTER_3.label());
        assertEquals("Dreivierteljahr (April–Dezember)", CalendarPeriod.THREE_QUARTERS_2.label());
        assertEquals("2027", CalendarPeriod.YEAR.fileLabel(2027));
        assertEquals("2027-04–06", CalendarPeriod.QUARTER_2.fileLabel(2027));
    }

    @Test
    void fileNamesAreAllowedOnWindows() {
        assertEquals("Anna Maria geb. X", PdfExportDialog.fileName("Anna \"Maria\" geb.: X?"));
        assertFalse(PdfExportDialog.fileName("???").isEmpty());
    }
}
