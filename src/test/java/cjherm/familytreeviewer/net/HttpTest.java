package cjherm.familytreeviewer.net;

import cjherm.familytreeviewer.config.AppSettings;
import com.sun.net.httpserver.HttpServer;
import org.junit.jupiter.api.AfterEach;
import org.junit.jupiter.api.BeforeEach;
import org.junit.jupiter.api.Test;

import java.io.IOException;
import java.net.InetSocketAddress;
import java.net.URI;
import java.net.http.HttpRequest;
import java.net.http.HttpResponse;
import java.nio.charset.StandardCharsets;
import java.util.concurrent.atomic.AtomicInteger;

import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertFalse;
import static org.junit.jupiter.api.Assertions.assertThrows;
import static org.junit.jupiter.api.Assertions.assertTrue;

/** The main switch for online functions: switched off, no request leaves the program. */
class HttpTest {

    private HttpServer server;
    private final AtomicInteger requests = new AtomicInteger();

    @BeforeEach
    void start() throws IOException {
        server = HttpServer.create(new InetSocketAddress("127.0.0.1", 0), 0);
        server.createContext("/", exchange -> {
            requests.incrementAndGet();
            byte[] body = "ok".getBytes(StandardCharsets.UTF_8);
            exchange.sendResponseHeaders(200, body.length);
            exchange.getResponseBody().write(body);
            exchange.close();
        });
        server.start();
        setAll(true);
    }

    @AfterEach
    void stop() {
        server.stop(0);
        setAll(true);
    }

    private static void setAll(boolean on) {
        AppSettings.setOnlineAllowed(on);
        AppSettings.setOnlineMap(on);
        AppSettings.setPlaceSearch(on);
    }

    private String get(Http.Feature feature) throws IOException {
        URI uri = URI.create("http://127.0.0.1:" + server.getAddress().getPort() + "/");
        return Http.send(feature, HttpRequest.newBuilder(uri).build(), HttpResponse.BodyHandlers.ofString()).body();
    }

    @Test
    void allowedFunctionsGoOnline() throws IOException {
        for (Http.Feature feature : Http.Feature.values()) {
            assertEquals("ok", get(feature));
        }
        assertEquals(Http.Feature.values().length, requests.get());
    }

    @Test
    void mainSwitchOffSendsNothing() {
        AppSettings.setOnlineAllowed(false); // the single functions stay ticked: the main switch alone decides
        for (Http.Feature feature : Http.Feature.values()) {
            assertFalse(feature.allowed(), feature.name());
            assertThrows(Http.NotAllowedException.class, () -> get(feature));
        }
        assertEquals(0, requests.get(), "no request may reach the server");
    }

    @Test
    void singleFunctionsCanBeSwitchedOff() throws IOException {
        AppSettings.setPlaceSearch(false);
        assertThrows(Http.NotAllowedException.class, () -> get(Http.Feature.PLACE_SEARCH));
        assertEquals("ok", get(Http.Feature.MAP_TILES));

        AppSettings.setPlaceSearch(true);
        AppSettings.setOnlineMap(false); // the place search only serves the map
        assertFalse(Http.Feature.PLACE_SEARCH.allowed());
        assertThrows(Http.NotAllowedException.class, () -> get(Http.Feature.MAP_TILES));
        assertTrue(Http.Feature.UPDATES.allowed());
        assertEquals(1, requests.get());
    }
}
