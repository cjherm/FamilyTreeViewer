package cjherm.familytreeviewer.ui;

import cjherm.familytreeviewer.model.Event;
import org.junit.jupiter.api.Test;

import static org.junit.jupiter.api.Assertions.assertEquals;

class MapServiceTest {

    private static final Event STUTTGART = new Event("14 MAR 1920", "Stuttgart, Baden-Württemberg, Deutschland");
    private static final Event WITH_COORDINATES = new Event("1920", "Stuttgart", 48.7758, 9.1829);

    @Test
    void searchByPlaceName() {
        assertEquals("https://www.openstreetmap.org/search?query=Stuttgart%2C%20Baden-W%C3%BCrttemberg%2C%20Deutschland",
                MapService.OPENSTREETMAP.url(STUTTGART));
        assertEquals("https://www.google.com/maps/search/?api=1&query=Stuttgart%2C%20Baden-W%C3%BCrttemberg%2C%20Deutschland",
                MapService.GOOGLE_MAPS.url(STUTTGART));
    }

    @Test
    void exactPointWhenCoordinatesExist() {
        assertEquals("https://www.openstreetmap.org/?mlat=48.775800&mlon=9.182900#map=13/48.775800/9.182900",
                MapService.OPENSTREETMAP.url(WITH_COORDINATES));
        assertEquals("https://www.google.com/maps/search/?api=1&query=48.775800%2C9.182900",
                MapService.GOOGLE_MAPS.url(WITH_COORDINATES));
    }
}
