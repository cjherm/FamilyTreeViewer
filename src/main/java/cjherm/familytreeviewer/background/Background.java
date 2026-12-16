package cjherm.familytreeviewer.background;

import cjherm.familytreeviewer.log.Log;

import java.util.concurrent.ThreadFactory;
import java.util.concurrent.atomic.AtomicInteger;

/**
 * The one way to run work in the background: named daemon threads whose failures always end up in
 * the log. Rules: never block the JavaFX thread with file or network work, and change the UI only on
 * the JavaFX thread ({@code Platform.runLater}). Tasks the user waits for use {@code ProgressDialog},
 * which runs on these threads too. Only {@code HangWatchdog} has its own thread, because it must not
 * depend on what it watches.
 */
public final class Background {

    /** Work that may fail. */
    @FunctionalInterface
    public interface Work {
        void run() throws Exception;
    }

    private Background() {
    }

    /**
     * Runs the work once in a new daemon thread.
     *
     * @param name    thread name (shows up in the log lines)
     * @param area    log area for a failure
     * @param failure log message (WARN) when the work fails, e.g. "Automatic check failed"
     */
    public static void run(String name, String area, String failure, Work work) {
        threads(name, area).newThread(() -> {
            try {
                work.run();
            } catch (InterruptedException e) {
                Thread.currentThread().interrupt();
                Log.warn(area, failure, e);
            } catch (Exception e) {
                Log.warn(area, failure, e);
            }
        }).start();
    }

    /**
     * Daemon threads for an executor. A failure that escapes a task is logged (ERROR) with the area;
     * tasks should still catch and report their expected failures themselves.
     *
     * @param name thread name; a number is appended from the second thread on
     */
    public static ThreadFactory threads(String name, String area) {
        AtomicInteger count = new AtomicInteger();
        return runnable -> {
            int n = count.incrementAndGet();
            Thread thread = new Thread(runnable, n == 1 ? name : name + " " + n);
            thread.setDaemon(true);
            thread.setUncaughtExceptionHandler((t, e) -> Log.error(area, "Unexpected failure in " + t.getName(), e));
            return thread;
        };
    }
}
