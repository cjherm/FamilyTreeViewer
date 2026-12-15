package de.familytreeviewer.ui;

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
 * HTTP-Zugriff auf die OpenStreetMap-Dienste (Kartenkacheln, Ortssuche Nominatim).
 * <p>
 * Die OSM-Nutzungsregeln verlangen eine Kennung des Programms im User-Agent; persönliche
 * Daten werden nicht mitgeschickt. Zertifikate werden mit dem Windows-Zertifikatsspeicher
 * geprüft, damit es auch mit Virenscannern klappt, die HTTPS-Verbindungen prüfen (z. B. Norton).
 */
final class OsmClient {

    static final String USER_AGENT = "FamilyTreeViewer/1.0 (Desktop-Programm fuer Familienchroniken)";

    private static final HttpClient CLIENT = createClient();

    private OsmClient() {
    }

    /** Lädt die Adresse; wirft {@link IOException} bei Verbindungsfehlern und HTTP-Fehlercodes. */
    static byte[] get(String url) throws IOException {
        HttpRequest request = HttpRequest.newBuilder(URI.create(url))
                .header("User-Agent", USER_AGENT)
                .header("Accept-Language", "de")
                .timeout(Duration.ofSeconds(20))
                .GET()
                .build();
        try {
            HttpResponse<byte[]> response = CLIENT.send(request, HttpResponse.BodyHandlers.ofByteArray());
            if (response.statusCode() != 200) {
                throw new IOException("HTTP " + response.statusCode() + " für " + url);
            }
            return response.body();
        } catch (InterruptedException e) {
            Thread.currentThread().interrupt();
            throw new IOException("Abgebrochen", e);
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
            // kein Windows (oder Speicher nicht lesbar): Standardzertifikate von Java verwenden
        }
        return builder.build();
    }
}
