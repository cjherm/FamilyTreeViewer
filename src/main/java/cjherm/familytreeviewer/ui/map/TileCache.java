package cjherm.familytreeviewer.ui.map;

import cjherm.familytreeviewer.background.Background;
import cjherm.familytreeviewer.log.Log;
import cjherm.familytreeviewer.net.Http;
import cjherm.familytreeviewer.net.OsmClient;
import javafx.application.Platform;
import javafx.scene.image.Image;

import java.io.ByteArrayInputStream;
import java.io.IOException;
import java.nio.file.Files;
import java.nio.file.Path;
import java.nio.file.StandardCopyOption;
import java.time.Duration;
import java.util.HashMap;
import java.util.HashSet;
import java.util.LinkedHashMap;
import java.util.Map;
import java.util.Set;
import java.util.concurrent.ExecutorService;
import java.util.concurrent.Executors;
import java.util.function.Consumer;

/**
 * Map tiles from OpenStreetMap: only loaded when they are visible, and cached in
 * {@code %LOCALAPPDATA%\FamilyTreeViewer\tiles}. This way areas viewed before are visible
 * without internet too; after {@link #MAX_AGE} they are renewed online (offline the old tile
 * stays). The OSM usage policies forbid preloading whole areas. At most two downloads at
 * the same time.
 */
final class TileCache {

    static final int TILE_SIZE = 256;
    private static final Duration MAX_AGE = Duration.ofDays(14);
    private static final int MEMORY_TILES = 300;

    // Static on purpose: one cache and one download queue for the whole program, shared by the map pages of
    // all chronicles opened while it runs (the tile server allows only few parallel downloads).
    private static final ExecutorService EXECUTOR = Executors.newFixedThreadPool(2, Background.threads("Map tiles", "map"));
    private static final Map<String, Image> MEMORY = new LinkedHashMap<>(64, 0.75f, true) {
        @Override
        protected boolean removeEldestEntry(Map.Entry<String, Image> eldest) {
            return size() > MEMORY_TILES;
        }
    };
    /** Tiles currently loading (only used on the JavaFX thread). */
    private static final Set<String> LOADING = new HashSet<>();
    /** Tiles that failed last with the time; only retried after {@link #RETRY_MILLIS}. */
    private static final Map<String, Long> FAILED = new HashMap<>();
    private static final long RETRY_MILLIS = 30_000;

    private TileCache() {
    }

    /** The tile if it is already in memory, otherwise {@code null}. */
    static Image cached(int zoom, int x, int y) {
        return MEMORY.get(key(zoom, x, y));
    }

    /**
     * Loads the tile in the background (disk, otherwise internet) and reports it on the
     * JavaFX thread; reports nothing if it cannot be obtained.
     */
    static void load(int zoom, int x, int y, Consumer<Image> onLoaded) {
        String key = key(zoom, x, y);
        Long failed = FAILED.get(key);
        if (failed != null && failed > System.currentTimeMillis() - RETRY_MILLIS || !LOADING.add(key)) {
            return;
        }
        EXECUTOR.execute(() -> {
            Image image = read(zoom, x, y);
            Platform.runLater(() -> {
                LOADING.remove(key);
                if (image != null) {
                    FAILED.remove(key);
                    MEMORY.put(key, image);
                    onLoaded.accept(image);
                } else {
                    FAILED.put(key, System.currentTimeMillis());
                }
            });
        });
    }

    /** Logged tile errors: only the first ones, an offline map would otherwise fill the log. */
    private static final java.util.concurrent.atomic.AtomicInteger FAILURES = new java.util.concurrent.atomic.AtomicInteger();
    private static final int LOGGED_FAILURES = 10;

    private static void logFailure(int zoom, int x, int y, IOException e) {
        int n = FAILURES.incrementAndGet();
        if (n <= LOGGED_FAILURES) {
            Log.warn("map", "Map tile " + zoom + "/" + x + "/" + y + " not loaded: " + e
                    + (n == LOGGED_FAILURES ? " (further tile errors are not logged)" : ""));
        }
    }

    private static Image read(int zoom, int x, int y) {
        Path file = directory().resolve(zoom + "/" + x + "/" + y + ".png");
        boolean fresh = false;
        try {
            fresh = Files.isRegularFile(file)
                    && Files.getLastModifiedTime(file).toMillis() > System.currentTimeMillis() - MAX_AGE.toMillis();
        } catch (IOException ignored) {
            // treat as missing
        }
        if (!fresh) {
            try {
                byte[] bytes = OsmClient.get(Http.Feature.MAP_TILES, "https://tile.openstreetmap.org/" + zoom + "/" + x + "/" + y + ".png");
                Files.createDirectories(file.getParent());
                Path temp = Files.createTempFile(file.getParent(), "tile", ".tmp");
                Files.write(temp, bytes);
                Files.move(temp, file, StandardCopyOption.REPLACE_EXISTING);
                return image(bytes);
            } catch (IOException e) {
                // offline or the like: an older tile from disk is better than none
                logFailure(zoom, x, y, e);
            }
        }
        try {
            return Files.isRegularFile(file) ? image(Files.readAllBytes(file)) : null;
        } catch (IOException e) {
            return null;
        }
    }

    private static Image image(byte[] bytes) {
        Image image = new Image(new ByteArrayInputStream(bytes));
        return image.isError() ? null : image;
    }

    private static Path directory() {
        String localAppData = System.getenv("LOCALAPPDATA");
        Path base = localAppData != null && !localAppData.isBlank()
                ? Path.of(localAppData)
                : Path.of(System.getProperty("user.home"), "AppData", "Local");
        return base.resolve("FamilyTreeViewer").resolve("tiles");
    }

    private static String key(int zoom, int x, int y) {
        return zoom + "/" + x + "/" + y;
    }
}
