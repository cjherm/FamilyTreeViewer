package cjherm.familytreeviewer.ui;

import cjherm.familytreeviewer.model.Event;

import java.net.URLEncoder;
import java.nio.charset.StandardCharsets;
import java.util.Locale;

/** Links to openstreetmap.org for opening a place in the browser. */
final class OsmLink {

    /** Name shown in the menu ("Im Browser öffnen (OpenStreetMap)"). */
    static final String SERVICE_NAME = "OpenStreetMap";

    private OsmLink() {
    }

    /** Map address for the event's place: exact coordinates, otherwise a search for the name. */
    static String url(Event event) {
        if (event.hasCoordinates()) {
            String la = number(event.latitude());
            String lo = number(event.longitude());
            return "https://www.openstreetmap.org/?mlat=" + la + "&mlon=" + lo + "#map=13/" + la + "/" + lo;
        }
        return "https://www.openstreetmap.org/search?query="
                + URLEncoder.encode(event.place().trim(), StandardCharsets.UTF_8).replace("+", "%20");
    }

    private static String number(double value) {
        return String.format(Locale.ROOT, "%.6f", value);
    }
}
