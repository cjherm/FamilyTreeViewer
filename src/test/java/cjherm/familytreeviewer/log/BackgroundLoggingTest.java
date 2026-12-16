package cjherm.familytreeviewer.log;

import cjherm.familytreeviewer.background.Background;
import org.junit.jupiter.api.AfterEach;
import org.junit.jupiter.api.Test;
import org.junit.jupiter.api.io.TempDir;

import java.io.IOException;
import java.nio.file.Files;
import java.nio.file.Path;
import java.util.concurrent.CountDownLatch;
import java.util.concurrent.TimeUnit;
import java.util.concurrent.atomic.AtomicReference;

import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertTrue;

/** {@link Background}: in this package because the test needs to open a log file. */
class BackgroundLoggingTest {

    @TempDir
    Path dir;

    @AfterEach
    void reset() {
        Log.close();
    }

    @Test
    void runsOnANamedDaemonThread() throws Exception {
        AtomicReference<Thread> thread = new AtomicReference<>();
        CountDownLatch done = new CountDownLatch(1);
        Background.run("test-work", "app", "failed", () -> {
            thread.set(Thread.currentThread());
            done.countDown();
        });
        assertTrue(done.await(5, TimeUnit.SECONDS));
        assertEquals("test-work", thread.get().getName());
        assertTrue(thread.get().isDaemon());
    }

    @Test
    void failuresAreLoggedWithAreaAndMessage() throws Exception {
        Path file = dir.resolve("test.log");
        Log.open(file);
        CountDownLatch started = new CountDownLatch(1);
        Background.run("test-fail", "update", "Automatic check failed", () -> {
            started.countDown();
            throw new IOException("no internet");
        });
        assertTrue(started.await(5, TimeUnit.SECONDS));
        String log = waitFor(file, "no internet");
        assertTrue(log.contains("WARN  [test-fail] update   Automatic check failed"), log);
    }

    @Test
    void executorThreadsAreNumberedDaemonsAndLogEscapedFailures() throws Exception {
        Path file = dir.resolve("test.log");
        Log.open(file);
        var factory = Background.threads("Map tiles", "map");
        Thread first = factory.newThread(() -> { });
        Thread second = factory.newThread(() -> {
            throw new IllegalStateException("broken tile");
        });
        assertEquals("Map tiles", first.getName());
        assertEquals("Map tiles 2", second.getName());
        assertTrue(first.isDaemon());
        second.start();
        second.join(5000);
        String log = waitFor(file, "broken tile");
        assertTrue(log.contains("ERROR [Map tiles 2] map      Unexpected failure in Map tiles 2"), log);
    }

    private static String waitFor(Path file, String text) throws Exception {
        for (int i = 0; i < 100; i++) {
            String content = Files.exists(file) ? Files.readString(file) : "";
            if (content.contains(text)) {
                return content;
            }
            Thread.sleep(50);
        }
        return Files.readString(file);
    }
}
