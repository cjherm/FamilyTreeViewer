package cjherm.familytreeviewer.model;

import org.junit.jupiter.params.ParameterizedTest;
import org.junit.jupiter.params.provider.CsvSource;

import static org.junit.jupiter.api.Assertions.assertEquals;

class GedcomDateTest {

    @ParameterizedTest
    @CsvSource(delimiter = '|', nullValues = "null", value = {
            "14 MAR 1920            | 19200314",
            "JUN 1946               | 19460600",
            "1978                   | 19780000",
            "ABT 1980               | 19800000",
            "BET 1900 AND 1910      | 19000000",
            "FROM 3 MAR 1950 TO 1960| 19500303",
            "irgendwann             | null",
    })
    void computesSortKey(String date, Integer expected) {
        assertEquals(expected, GedcomDate.sortKey(date));
    }
}
