package cjherm.familytreeviewer.net;

import cjherm.familytreeviewer.problem.Problem;
import cjherm.familytreeviewer.problem.ProblemException;

import java.io.IOException;
import java.net.URI;
import java.net.http.HttpRequest;
import java.net.http.HttpResponse;
import java.time.Duration;
import java.util.Locale;

/**
 * HTTP access to the OpenStreetMap services (map tiles, place search Nominatim).
 * <p>
 * The OSM usage policies require an identification of the program in the User-Agent
 * ({@link Http#USER_AGENT}); no personal data is sent.
 */
public final class OsmClient {

    private OsmClient() {
    }

    /**
     * Loads the address; throws {@link IOException} on connection errors and HTTP error codes, and
     * {@link Http.NotAllowedException} if the online function is switched off.
     */
    public static byte[] get(Http.Feature feature, String url) throws IOException {
        HttpRequest request = HttpRequest.newBuilder(URI.create(url))
                .header("User-Agent", Http.USER_AGENT)
                .header("Accept-Language", Locale.getDefault().getLanguage()) // the UI language (set at start)
                .timeout(Duration.ofSeconds(20))
                .GET()
                .build();
        HttpResponse<byte[]> response = Http.send(feature, request, HttpResponse.BodyHandlers.ofByteArray());
        if (response.statusCode() != 200) {
            // only the host: the address of a place search contains the place name
            throw new ProblemException(Problem.MAP_HTTP_ERROR, response.statusCode(), request.uri().getHost());
        }
        return response.body();
    }
}
