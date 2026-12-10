package de.familytreeviewer.ui;

import de.familytreeviewer.model.Event;

import java.net.URLEncoder;
import java.nio.charset.StandardCharsets;
import java.util.Locale;

/** Kartendienste, in denen Orte im Browser geöffnet werden. */
public enum MapService {

    OPENSTREETMAP("OpenStreetMap") {
        @Override
        String searchUrl(String place) {
            return "https://www.openstreetmap.org/search?query=" + encode(place);
        }

        @Override
        String pointUrl(double lat, double lon) {
            String la = number(lat);
            String lo = number(lon);
            return "https://www.openstreetmap.org/?mlat=" + la + "&mlon=" + lo + "#map=13/" + la + "/" + lo;
        }
    },
    GOOGLE_MAPS("Google Maps") {
        @Override
        String searchUrl(String place) {
            return "https://www.google.com/maps/search/?api=1&query=" + encode(place);
        }

        @Override
        String pointUrl(double lat, double lon) {
            return "https://www.google.com/maps/search/?api=1&query=" + number(lat) + "%2C" + number(lon);
        }
    };

    private final String title;

    MapService(String title) {
        this.title = title;
    }

    abstract String searchUrl(String place);

    abstract String pointUrl(double lat, double lon);

    /** Adresse der Karte für den Ort des Ereignisses: genaue Koordinaten, sonst eine Suche nach dem Namen. */
    String url(Event event) {
        return event.hasCoordinates()
                ? pointUrl(event.latitude(), event.longitude())
                : searchUrl(event.place());
    }

    @Override
    public String toString() {
        return title;
    }

    private static String encode(String text) {
        return URLEncoder.encode(text.trim(), StandardCharsets.UTF_8).replace("+", "%20");
    }

    private static String number(double value) {
        return String.format(Locale.ROOT, "%.6f", value);
    }
}
