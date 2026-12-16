package cjherm.familytreeviewer;

import javax.net.ssl.SSLContext;
import javax.net.ssl.TrustManagerFactory;
import java.net.http.HttpClient;
import java.security.KeyStore;
import java.time.Duration;

/**
 * The shared HTTP client (map, place search, updates).
 * <p>
 * Certificates are checked against the Windows certificate store, so it also works with virus
 * scanners that inspect HTTPS connections (e.g. Norton).
 */
public final class Http {

    /** Identifies the program (required by the OpenStreetMap and GitHub usage policies); no personal data. */
    public static final String USER_AGENT =
            "FamilyTreeViewer/" + AppVersion.version() + " (desktop application for family chronicles)";

    private static final HttpClient CLIENT = createClient();

    private Http() {
    }

    public static HttpClient client() {
        return CLIENT;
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
