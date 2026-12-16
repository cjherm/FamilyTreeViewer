package cjherm.familytreeviewer.model;

import cjherm.familytreeviewer.gedcom.GedcomNode;
import cjherm.familytreeviewer.gedcom.GedcomParser;
import org.junit.jupiter.api.Test;

import java.util.List;

import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertFalse;
import static org.junit.jupiter.api.Assertions.assertNull;
import static org.junit.jupiter.api.Assertions.assertTrue;

class EventTest {

    @Test
    void readsCoordinatesFromPlaceMap() throws Exception {
        Event event = Event.from(birth("""
                0 @I1@ INDI
                1 BIRT
                2 DATE 14 MAR 1920
                2 PLAC Stuttgart
                3 MAP
                4 LATI N48.7758
                4 LONG E9.1829
                """));
        assertTrue(event.hasCoordinates());
        assertEquals(48.7758, event.latitude(), 1e-9);
        assertEquals(9.1829, event.longitude(), 1e-9);
    }

    @Test
    void southAndWestAreNegative() {
        assertEquals(-33.8688, Event.coordinate("S33.8688", 'N', 'S', 90), 1e-9);
        assertEquals(-0.1278, Event.coordinate("W0.1278", 'E', 'W', 180), 1e-9);
        assertEquals(12.5, Event.coordinate("12,5", 'E', 'W', 180), 1e-9);
        assertNull(Event.coordinate("N95", 'N', 'S', 90));
        assertNull(Event.coordinate("irgendwo", 'N', 'S', 90));
    }

    @Test
    void noCoordinatesWithoutMapOrWithOnlyOneValue() throws Exception {
        assertFalse(Event.from(birth("""
                0 @I1@ INDI
                1 BIRT
                2 PLAC Stuttgart
                """)).hasCoordinates());
        assertFalse(Event.from(birth("""
                0 @I1@ INDI
                1 BIRT
                2 PLAC Stuttgart
                3 MAP
                4 LATI N48.7758
                """)).hasCoordinates());
    }

    private static GedcomNode birth(String gedcom) throws Exception {
        List<GedcomNode> records = new GedcomParser().parse("0 HEAD\n" + gedcom + "0 TRLR\n");
        return records.stream().filter(r -> "INDI".equals(r.getTag())).findFirst().orElseThrow()
                .child("BIRT").orElseThrow();
    }
}
