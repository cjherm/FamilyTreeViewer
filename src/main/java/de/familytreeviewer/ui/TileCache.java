package de.familytreeviewer.ui;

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
 * Kartenkacheln von OpenStreetMap: werden erst geladen, wenn sie sichtbar sind, und in
 * {@code %LOCALAPPDATA%\FamilyTreeViewer\tiles} zwischengespeichert. So sind schon
 * angesehene Gegenden auch ohne Internet sichtbar; nach {@link #MAX_AGE} wird online
 * erneuert (offline bleibt die alte Kachel). Ganze Gegenden vorab zu laden, verbieten die
 * OSM-Nutzungsregeln. Höchstens zwei Downloads gleichzeitig.
 */
final class TileCache {

    static final int TILE_SIZE = 256;
    private static final Duration MAX_AGE = Duration.ofDays(14);
    private static final int MEMORY_TILES = 300;

    private static final ExecutorService EXECUTOR = Executors.newFixedThreadPool(2, r -> {
        Thread thread = new Thread(r, "Kartenkacheln");
        thread.setDaemon(true);
        return thread;
    });
    private static final Map<String, Image> MEMORY = new LinkedHashMap<>(64, 0.75f, true) {
        @Override
        protected boolean removeEldestEntry(Map.Entry<String, Image> eldest) {
            return size() > MEMORY_TILES;
        }
    };
    /** Gerade ladende Kacheln (nur im JavaFX-Thread benutzt). */
    private static final Set<String> LOADING = new HashSet<>();
    /** Zuletzt erfolglos versuchte Kacheln mit Zeitpunkt; erst nach {@link #RETRY_MILLIS} erneut. */
    private static final Map<String, Long> FAILED = new HashMap<>();
    private static final long RETRY_MILLIS = 30_000;

    private TileCache() {
    }

    /** Die Kachel, falls sie schon im Speicher ist, sonst {@code null}. */
    static Image cached(int zoom, int x, int y) {
        return MEMORY.get(key(zoom, x, y));
    }

    /**
     * Lädt die Kachel im Hintergrund (Festplatte, sonst Internet) und meldet sie im
     * JavaFX-Thread; meldet nichts, wenn sie nicht zu bekommen ist.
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

    private static Image read(int zoom, int x, int y) {
        Path file = directory().resolve(zoom + "/" + x + "/" + y + ".png");
        boolean fresh = false;
        try {
            fresh = Files.isRegularFile(file)
                    && Files.getLastModifiedTime(file).toMillis() > System.currentTimeMillis() - MAX_AGE.toMillis();
        } catch (IOException ignored) {
            // wie nicht vorhanden behandeln
        }
        if (!fresh) {
            try {
                byte[] bytes = OsmClient.get("https://tile.openstreetmap.org/" + zoom + "/" + x + "/" + y + ".png");
                Files.createDirectories(file.getParent());
                Path temp = Files.createTempFile(file.getParent(), "tile", ".tmp");
                Files.write(temp, bytes);
                Files.move(temp, file, StandardCopyOption.REPLACE_EXISTING);
                return image(bytes);
            } catch (IOException e) {
                // offline o. Ä.: eine ältere Kachel von der Festplatte ist besser als keine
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
