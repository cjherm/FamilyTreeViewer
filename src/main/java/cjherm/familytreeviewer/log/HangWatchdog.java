package cjherm.familytreeviewer.log;

import java.lang.management.LockInfo;
import java.lang.management.ManagementFactory;
import java.lang.management.ThreadInfo;
import java.util.Arrays;
import java.util.Comparator;
import java.util.function.Consumer;
import java.util.function.LongSupplier;

/**
 * Notices when the user interface stops responding: once a second it sends a small task to the
 * UI thread; if that has not run after {@link #THRESHOLD_MILLIS}, a snapshot of all threads goes
 * into the log (it shows where the program is stuck), and when the UI responds again, how long
 * it hung.
 */
public final class HangWatchdog {

    static final long THRESHOLD_MILLIS = 5_000;
    private static final long INTERVAL_MILLIS = 1_000;

    private final Consumer<Runnable> uiThread;
    private final LongSupplier clock;
    private final long threshold;

    private boolean waiting;
    private long sentAt;
    private boolean reported;

    /**
     * @param uiThread runs a task on the UI thread (e.g. {@code Platform::runLater})
     * @param clock    milliseconds (e.g. {@code System::currentTimeMillis})
     */
    HangWatchdog(Consumer<Runnable> uiThread, LongSupplier clock, long threshold) {
        this.uiThread = uiThread;
        this.clock = clock;
        this.threshold = threshold;
    }

    /** Starts watching the UI thread in a background thread (ends with the program). */
    public static void start(Consumer<Runnable> uiThread) {
        HangWatchdog watchdog = new HangWatchdog(uiThread, System::currentTimeMillis, THRESHOLD_MILLIS);
        Thread thread = new Thread(() -> {
            while (true) {
                watchdog.tick();
                try {
                    Thread.sleep(INTERVAL_MILLIS);
                } catch (InterruptedException e) {
                    return;
                }
            }
        }, "Hang watchdog");
        thread.setDaemon(true);
        thread.start();
    }

    /** One check: send a task to the UI thread, or report if the last one is overdue. */
    synchronized void tick() {
        long now = clock.getAsLong();
        if (!waiting) {
            waiting = true;
            sentAt = now;
            uiThread.accept(this::answered);
            return;
        }
        long late = now - sentAt;
        if (late >= threshold && !reported) {
            reported = true;
            Log.warn("ui", "The user interface has not responded for " + late / 1000 + " s. Threads:"
                    + System.lineSeparator() + threadDump());
        }
    }

    private synchronized void answered() {
        long late = clock.getAsLong() - sentAt;
        waiting = false;
        if (reported) {
            reported = false;
            Log.warn("ui", "The user interface responds again after " + late / 1000 + " s.");
        }
    }

    /** All threads with state, held locks and complete stack trace; the UI thread first. */
    static String threadDump() {
        ThreadInfo[] threads = ManagementFactory.getThreadMXBean().dumpAllThreads(true, true);
        Arrays.sort(threads, Comparator.comparing((ThreadInfo t) -> !t.getThreadName().startsWith("JavaFX Application"))
                .thenComparing(ThreadInfo::getThreadName));
        String nl = System.lineSeparator();
        StringBuilder text = new StringBuilder();
        for (ThreadInfo info : threads) {
            text.append('"').append(info.getThreadName()).append("\" ").append(info.getThreadState());
            if (info.getLockName() != null) {
                text.append(" waiting for ").append(info.getLockName());
                if (info.getLockOwnerName() != null) {
                    text.append(" held by \"").append(info.getLockOwnerName()).append('"');
                }
            }
            text.append(nl);
            for (StackTraceElement frame : info.getStackTrace()) {
                text.append("    at ").append(frame).append(nl);
            }
            for (LockInfo lock : info.getLockedSynchronizers()) {
                text.append("    holds ").append(lock).append(nl);
            }
            text.append(nl);
        }
        return text.toString().strip();
    }
}
