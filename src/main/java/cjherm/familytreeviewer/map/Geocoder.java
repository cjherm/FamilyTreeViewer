package cjherm.familytreeviewer.map;

import cjherm.familytreeviewer.background.Background;
import cjherm.familytreeviewer.model.Coordinates;
import cjherm.familytreeviewer.net.Http;
import cjherm.familytreeviewer.net.OsmClient;
import cjherm.familytreeviewer.problem.Problem;
import cjherm.familytreeviewer.problem.ProblemException;

import java.io.IOException;
import java.net.URLEncoder;
import java.nio.charset.StandardCharsets;
import java.util.Map;
import java.util.Optional;
import java.util.concurrent.CompletableFuture;
import java.util.concurrent.ConcurrentHashMap;
import java.util.concurrent.ExecutorService;
import java.util.concurrent.Executors;
import java.util.regex.Matcher;
import java.util.regex.Pattern;

/**
 * Looks up coordinates for place names via Nominatim (OpenStreetMap). Only the place name is
 * sent. Following the usage policy, at most one request per second, one after another;
 * results (also "not found") are remembered for the session.
 */
public final class Geocoder {

    private static final long MIN_INTERVAL_MILLIS = 1100;
    private static final Pattern LAT = Pattern.compile("\"lat\"\\s*:\\s*\"(-?[0-9.]+)\"");
    private static final Pattern LON = Pattern.compile("\"lon\"\\s*:\\s*\"(-?[0-9.]+)\"");

    private static final ExecutorService EXECUTOR = Executors.newSingleThreadExecutor(Background.threads("Place search", "map"));
    // Static on purpose: Nominatim allows at most one request per second for the whole program, and places
    // already looked up are not asked again while it runs (whichever chronicle is open).
    private static final Map<String, Optional<Coordinates>> RESULTS = new ConcurrentHashMap<>();
    private static long lastRequest;

    private Geocoder() {
    }

    /**
     * Coordinates of the place; empty if it was not found. Fails with an
     * {@link IOException} if the service cannot be reached.
     */
    public static CompletableFuture<Optional<Coordinates>> find(String place) {
        String key = place.trim();
        Optional<Coordinates> known = RESULTS.get(key);
        if (known != null) {
            return CompletableFuture.completedFuture(known);
        }
        CompletableFuture<Optional<Coordinates>> result = new CompletableFuture<>();
        EXECUTOR.execute(() -> {
            try {
                Optional<Coordinates> point = RESULTS.containsKey(key) ? RESULTS.get(key) : request(key);
                RESULTS.put(key, point);
                result.complete(point);
            } catch (IOException | RuntimeException e) {
                result.completeExceptionally(e); // the caller reports it
            }
        });
        return result;
    }

    private static Optional<Coordinates> request(String place) throws IOException {
        long wait = lastRequest + MIN_INTERVAL_MILLIS - System.currentTimeMillis();
        if (wait > 0) {
            try {
                Thread.sleep(wait);
            } catch (InterruptedException e) {
                Thread.currentThread().interrupt();
                throw new ProblemException(Problem.INTERRUPTED, e);
            }
        }
        lastRequest = System.currentTimeMillis();
        String url = "https://nominatim.openstreetmap.org/search?format=jsonv2&limit=1&q="
                + URLEncoder.encode(place, StandardCharsets.UTF_8);
        String json = new String(OsmClient.get(Http.Feature.PLACE_SEARCH, url), StandardCharsets.UTF_8);
        Matcher lat = LAT.matcher(json);
        Matcher lon = LON.matcher(json);
        if (!lat.find() || !lon.find()) {
            return Optional.empty();
        }
        try {
            return Optional.of(new Coordinates(Double.parseDouble(lat.group(1)), Double.parseDouble(lon.group(1))));
        } catch (NumberFormatException e) {
            return Optional.empty();
        }
    }
}
