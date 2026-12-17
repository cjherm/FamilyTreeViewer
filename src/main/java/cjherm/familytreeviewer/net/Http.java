package cjherm.familytreeviewer.net;

import cjherm.familytreeviewer.config.AppSettings;
import cjherm.familytreeviewer.config.AppVersion;
import cjherm.familytreeviewer.log.Log;
import cjherm.familytreeviewer.problem.Problem;
import cjherm.familytreeviewer.problem.ProblemException;

import javax.net.ssl.SSLContext;
import javax.net.ssl.TrustManagerFactory;
import java.io.IOException;
import java.net.http.HttpClient;
import java.net.http.HttpRequest;
import java.net.http.HttpResponse;
import java.security.KeyStore;

/**
 * The only way of the program into the internet: every request goes through {@link #send}, which
 * first checks whether the online function is allowed in the settings ("Online functions").
 * The client itself is not handed out, so no request can bypass that check.
 * <p>
 * Certificates are checked against the Windows certificate store, so it also works with virus
 * scanners that inspect HTTPS connections (e.g. Norton).
 */
public final class Http {

    /** Identifies the program (required by the OpenStreetMap and GitHub usage policies); no personal data. */
    public static final String USER_AGENT =
            "FamilyTreeViewer/" + AppVersion.version() + " (desktop application for family chronicles)";

    /** The online functions of the program; each one can be switched off in the settings. */
    public enum Feature {
        /** Map tiles from OpenStreetMap for the "Map" page. */
        MAP_TILES,
        /** Coordinates of places without them (Nominatim); only used for the map. */
        PLACE_SEARCH,
        /** Looking for and downloading updates (GitHub), automatically or on request. */
        UPDATES;

        /** Whether the function may go online now: never if online functions are not allowed at all. */
        public boolean allowed() {
            if (!AppSettings.isOnlineAllowed()) {
                return false;
            }
            return switch (this) {
                case MAP_TILES -> AppSettings.isOnlineMap();
                case PLACE_SEARCH -> AppSettings.isOnlineMap() && AppSettings.isPlaceSearch();
                case UPDATES -> true; // the automatic check additionally needs AppSettings.isAutoUpdateCheck()
            };
        }
    }

    /** Thrown instead of a connection when the online function is switched off. */
    public static final class NotAllowedException extends ProblemException {
        private static final long serialVersionUID = 1L;

        NotAllowedException() {
            super(Problem.ONLINE_NOT_ALLOWED);
        }
    }

    private static final HttpClient CLIENT = createClient();

    private Http() {
    }

    /**
     * Sends the request for the given online function.
     *
     * @throws NotAllowedException if the function is switched off; nothing is sent then
     */
    public static <T> HttpResponse<T> send(Feature feature, HttpRequest request, HttpResponse.BodyHandler<T> handler)
            throws IOException {
        if (!feature.allowed()) {
            Log.debug("online", feature + " blocked (switched off): nothing sent");
            throw new NotAllowedException();
        }
        Log.debug("online", feature + " " + request.method() + " " + request.uri().getHost()
                + (feature == Feature.PLACE_SEARCH ? "" : request.uri().getPath())); // no place names
        try {
            return CLIENT.send(request, handler);
        } catch (InterruptedException e) {
            Thread.currentThread().interrupt();
            throw new ProblemException(Problem.INTERRUPTED, e);
        }
    }

    private static HttpClient createClient() {
        HttpClient.Builder builder = HttpClient.newBuilder()
                // HTTP/1.1: with HTTP/2, downloads from GitHub came in at about 250 KB/s instead of
                // about 6 MB/s (measured 2026-12-16, probably together with the virus scanner's HTTPS check)
                .version(HttpClient.Version.HTTP_1_1)
                // no connectTimeout: in Java 17 its timer is not stopped after a redirect (GitHub redirects
                // downloads) and then closes the running download; the requests set their own timeouts
                .followRedirects(HttpClient.Redirect.NORMAL);
        try {
            KeyStore windows = KeyStore.getInstance("Windows-ROOT");
            windows.load(null, null);
            TrustManagerFactory trust = TrustManagerFactory.getInstance(TrustManagerFactory.getDefaultAlgorithm());
            trust.init(windows);
            SSLContext context = SSLContext.getInstance("TLS");
            context.init(null, trust.getTrustManagers(), null);
            builder.sslContext(context);
        } catch (Exception e) {
            // no Windows (or store not readable): use Java's default certificates
            Log.warn("online", "Windows certificate store not usable, using Java's certificates: " + e);
        }
        return builder.build();
    }
}
