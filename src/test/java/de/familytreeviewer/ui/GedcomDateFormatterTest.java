package de.familytreeviewer.ui;

import org.junit.jupiter.params.ParameterizedTest;
import org.junit.jupiter.params.provider.CsvSource;

import static org.junit.jupiter.api.Assertions.assertEquals;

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
}
