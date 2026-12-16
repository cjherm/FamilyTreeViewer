package cjherm.familytreeviewer.ui;

import cjherm.familytreeviewer.texts.Texts;

import javax.net.ssl.SSLContext;
import javax.net.ssl.TrustManagerFactory;
import java.io.IOException;
import java.net.URI;
import java.net.http.HttpClient;
import java.net.http.HttpRequest;
import java.net.http.HttpResponse;
import java.security.KeyStore;
import java.time.Duration;

/**
 * HTTP access to the OpenStreetMap services (map tiles, place search Nominatim).
 * <p>
 * The OSM usage policies require an identification of the program in the User-Agent; no
 * personal data is sent. Certificates are checked against the Windows certificate store, so
 * it also works with virus scanners that inspect HTTPS connections (e.g. Norton).
 */
final class OsmClient {

    static final String USER_AGENT = "FamilyTreeViewer/1.0 (desktop application for family chronicles)";

    private static final HttpClient CLIENT = createClient();

    private OsmClient() {
    }

    /** Loads the address; throws {@link IOException} on connection errors and HTTP error codes. */
    static byte[] get(String url) throws IOException {
        HttpRequest request = HttpRequest.newBuilder(URI.create(url))
                .header("User-Agent", USER_AGENT)
                .header("Accept-Language", Texts.locale().getLanguage())
                .timeout(Duration.ofSeconds(20))
                .GET()
                .build();
        try {
            HttpResponse<byte[]> response = CLIENT.send(request, HttpResponse.BodyHandlers.ofByteArray());
            if (response.statusCode() != 200) {
                throw new IOException(Texts.get("map.httpError", response.statusCode(), url));
            }
            return response.body();
        } catch (InterruptedException e) {
            Thread.currentThread().interrupt();
            throw new IOException(Texts.get("common.interrupted"), e);
        }
    }

    private static HttpClient createClient() {
        HttpClient.Builder builder = HttpClient.newBuilder()
                .connectTimeout(Duration.ofSeconds(10))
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
        }
        return builder.build();
    }
}
