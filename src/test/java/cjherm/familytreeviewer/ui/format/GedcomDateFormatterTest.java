package cjherm.familytreeviewer.ui.format;

import java.time.LocalDate;

import org.junit.jupiter.params.ParameterizedTest;
import org.junit.jupiter.params.provider.CsvSource;

import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertFalse;
import static org.junit.jupiter.api.Assertions.assertTrue;

class GedcomDateFormatterTest {

    @ParameterizedTest
    @CsvSource(delimiter = '|', value = {
            "14 MAR 1920            | 14.03.1920",
            "3 DEC 1977             | 03.12.1977",
            "JUN 1946               | Juni 1946",
            "1978                   | 1978",
            "ABT 1980               | ca. 1980",
            "BEF 2 NOV 1995         | vor 02.11.1995",
            "AFT 1900               | nach 1900",
            "BET 1900 AND 1910      | zwischen 1900 und 1910",
            "FROM MAR 1950 TO 1960  | von März 1950 bis 1960",
            "irgendwann im Sommer   | irgendwann im Sommer",
    })
    void formatsDates(String gedcom, String expected) {
        assertEquals(expected, GedcomDateFormatter.format(gedcom));
    }

    @ParameterizedTest
    @CsvSource(delimiter = '|', value = {
            "14.03.1920              | 14 MAR 1920",
            "3.12.1977               | 3 DEC 1977",
            "03.1920                 | MAR 1920",
            "März 1950               | MAR 1950",
            "14. März 1950           | 14 MAR 1950",
            "1978                    | 1978",
            "ca. 1980                | ABT 1980",
            "vor 02.11.1995          | BEF 2 NOV 1995",
            "nach 1900               | AFT 1900",
            "zwischen 1900 und 1910  | BET 1900 AND 1910",
            "von März 1950 bis 1960  | FROM MAR 1950 TO 1960",
            "14 mar 1920             | 14 MAR 1920",
            "irgendwann im Sommer    | irgendwann im Sommer",
    })
    void parsesInput(String input, String expected) {
        assertEquals(expected, GedcomDateFormatter.toGedcom(input));
    }

    @ParameterizedTest
    @CsvSource(delimiter = '|', value = {
            "14 MAR 1920", "JUN 1946", "1978", "ABT 1980", "BEF 2 NOV 1995",
            "BET 1900 AND 1910", "FROM MAR 1950 TO 1960", "EST 1850", "CAL 1700",
    })
    void formatAndParseRoundTrip(String gedcom) {
        assertEquals(gedcom, GedcomDateFormatter.toGedcom(GedcomDateFormatter.format(gedcom)));
    }

    @ParameterizedTest
    @CsvSource(delimiter = '|', value = {
            "2022", "März 2022", "märz 2022", "03.2022", "03.03.2022", "3.3.2022", "3. März 2022", "3 März 2022",
            "29.02.2024", "ca. 1950", "um 1950", "vor 1920", "nach 03.1980", "zwischen 1900 und 1910",
            "von 1990 bis 1998", "ab 2001", "14 MAR 1920", "''"
    })
    void acceptedDateInput(String input) {
        assertTrue(GedcomDateFormatter.isValidInput(input), input);
    }

    @ParameterizedTest
    @CsvSource(delimiter = '|', value = {
            "gestern", "März", "13.2022", "31.02.2022", "29.02.2023", "2022-03-03", "3. Mrz 2022", "ca.",
            "zwischen 1900", "von 1990 und 1998", "1950 ca.", "12345", "Weihnachten 1950"
    })
    void rejectedDateInput(String input) {
        assertFalse(GedcomDateFormatter.isValidInput(input), input);
    }

    /** Today in these tests: 21 December 2026. */
    @ParameterizedTest
    @CsvSource(delimiter = ';', value = {
            "21.12.2026; false", "22.12.2026; true", "2026; false", "Dezember 2026; false", "12.2026; false",
            "2027; true", "Januar 2027; true", "ca. 2026; false", "ca. 2027; true", "vor 2030; true", "vor 2026; false",
            "nach 2027; true", "zwischen 2020 und 2030; true", "zwischen 2020 und 2025; false", "von 2024 bis 2027; true",
            "von 2030 bis 2031; true", "1920; false", "'' ; false"})
    void datesAfterTodayAreInTheFuture(String input, boolean future) {
        assertEquals(future, GedcomDateFormatter.isInFuture(input, LocalDate.of(2026, 12, 21)), input);
    }
}
