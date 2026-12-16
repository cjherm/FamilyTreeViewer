package cjherm.familytreeviewer.map;

import cjherm.familytreeviewer.model.Event;
import org.junit.jupiter.api.Test;

import static org.junit.jupiter.api.Assertions.assertEquals;

class OsmLinkTest {

    private static final Event STUTTGART = new Event("14 MAR 1920", "Stuttgart, Baden-Württemberg, Deutschland");
    private static final Event WITH_COORDINATES = new Event("1920", "Stuttgart", 48.7758, 9.1829);

    @Test
    void searchByPlaceName() {
        assertEquals("https://www.openstreetmap.org/search?query=Stuttgart%2C%20Baden-W%C3%BCrttemberg%2C%20Deutschland",
                OsmLink.url(STUTTGART));
    }

    @Test
    void exactPointWhenCoordinatesExist() {
        assertEquals("https://www.openstreetmap.org/?mlat=48.775800&mlon=9.182900#map=13/48.775800/9.182900",
                OsmLink.url(WITH_COORDINATES));
    }
}
