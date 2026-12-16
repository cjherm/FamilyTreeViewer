package cjherm.familytreeviewer.ui;

import cjherm.familytreeviewer.Http;
import cjherm.familytreeviewer.texts.Texts;

import java.io.IOException;
import java.net.URI;
import java.net.http.HttpRequest;
import java.net.http.HttpResponse;
import java.time.Duration;

/**
 * HTTP access to the OpenStreetMap services (map tiles, place search Nominatim).
 * <p>
 * The OSM usage policies require an identification of the program in the User-Agent
 * ({@link Http#USER_AGENT}); no personal data is sent.
 */
final class OsmClient {

    private OsmClient() {
    }

    /** Loads the address; throws {@link IOException} on connection errors and HTTP error codes. */
    static byte[] get(String url) throws IOException {
        HttpRequest request = HttpRequest.newBuilder(URI.create(url))
                .header("User-Agent", Http.USER_AGENT)
                .header("Accept-Language", Texts.locale().getLanguage())
                .timeout(Duration.ofSeconds(20))
                .GET()
                .build();
        try {
            HttpResponse<byte[]> response = Http.client().send(request, HttpResponse.BodyHandlers.ofByteArray());
            if (response.statusCode() != 200) {
                throw new IOException(Texts.get("map.httpError", response.statusCode(), url));
            }
            return response.body();
        } catch (InterruptedException e) {
            Thread.currentThread().interrupt();
            throw new IOException(Texts.get("common.interrupted"), e);
        }
    }
}
