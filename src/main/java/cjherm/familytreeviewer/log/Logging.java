package cjherm.familytreeviewer.log;

import cjherm.familytreeviewer.app.AppSettings;
import cjherm.familytreeviewer.app.AppVersion;

import java.lang.management.ManagementFactory;
import java.nio.file.Path;
import java.util.List;
import java.util.function.Consumer;
import java.util.logging.Handler;
import java.util.logging.Level;
import java.util.logging.LogManager;
import java.util.logging.LogRecord;
import java.util.logging.Logger;

/**
 * Sets up the log at program start (see {@link Log} for the format and the rules):
 * <ul>
 *   <li>one file per start ({@link LogFiles}) with a header about program, system and settings,</li>
 *   <li>a warning if the previous start did not end normally (crash, hang, killed),</li>
 *   <li>Java crash reports of earlier starts moved into the log folder ({@link CrashReports}),</li>
 *   <li>every uncaught exception on any thread logged as ERROR,</li>
 *   <li>messages of Java and JavaFX themselves ({@code java.util.logging}, e.g. CSS problems) logged too.</li>
 * </ul>
 * {@link #watchUserInterface} starts the {@link HangWatchdog} once JavaFX runs.
 */
public final class Logging {

    private Logging() {
    }

    /** First thing at program start; never throws. */
    public static void start() {
        try {
            Path file = LogFiles.start();
            if (file == null) {
                return; // no log this time
            }
            Log.open(file);
            Log.setDebug(AppSettings.isDetailedLogging());
            header(file);
            checkPreviousRun(file);
            collectCrashReports();
            Thread.setDefaultUncaughtExceptionHandler((thread, error) ->
                    Log.error("app", "Uncaught exception in thread \"" + thread.getName() + "\"", error));
            bridgeJavaLogging();
        } catch (RuntimeException e) {
            // logging must never stop the program
        }
    }

    /** Watches the user interface for hangs (call once JavaFX runs, e.g. with {@code Platform::runLater}). */
    public static void watchUserInterface(Consumer<Runnable> uiThread) {
        HangWatchdog.start(uiThread);
    }

    /** At a normal program end: writes the end marker. */
    public static void end() {
        Log.info("app", "Exit");
        Log.close();
    }

    private static void header(Path file) {
        Runtime runtime = Runtime.getRuntime();
        String built = AppVersion.built() == null ? "unknown" : AppVersion.built().toString();
        String exe = System.getProperty("jpackage.app-path");
        Log.info("app", String.join(System.lineSeparator(),
                "FamilyTreeViewer " + AppVersion.version() + " (built " + built + ") started",
                "Log file: " + file.getFileName() + ", detailed logging " + (Log.isDebug() ? "on" : "off"),
                "Program: " + (exe == null ? "not the built program (development)" : Log.path(Path.of(exe))),
                "Windows: " + System.getProperty("os.name") + " " + System.getProperty("os.version")
                        + " (" + System.getProperty("os.arch") + ")",
                "Java: " + System.getProperty("java.vendor") + " " + System.getProperty("java.runtime.version")
                        + ", max memory " + runtime.maxMemory() / (1024 * 1024) + " MB, "
                        + runtime.availableProcessors() + " processors",
                "JVM options: " + Log.withoutUserName(String.join(" ", ManagementFactory.getRuntimeMXBean().getInputArguments())),
                "Locale: " + java.util.Locale.getDefault() + ", time zone " + java.util.TimeZone.getDefault().getID(),
                "Settings: " + AppSettings.summary()));
    }

    private static void checkPreviousRun(Path current) {
        Path previous = LogFiles.previous(current.getParent(), current);
        if (previous != null && LogFiles.endOf(previous) == LogFiles.End.ABNORMAL) {
            Log.warn("app", "The previous start (" + previous.getFileName() + ") did not end normally: crashed, "
                    + "hung and was ended by the user, or Windows was shut down while it ran.");
        }
    }

    private static void collectCrashReports() {
        List<Path> moved = CrashReports.collect(CrashReports.candidates(), LogFiles.directory());
        for (Path report : moved) {
            Log.warn("app", "Java crash report of an earlier start moved to " + report.getFileName() + ":"
                    + System.lineSeparator() + CrashReports.summary(report));
        }
    }

    /** Messages of Java and JavaFX (java.util.logging) go into the log as well. */
    private static void bridgeJavaLogging() {
        LogManager.getLogManager().reset();
        Logger root = Logger.getLogger("");
        root.setLevel(Level.INFO);
        root.addHandler(new Handler() {
            @Override
            public void publish(LogRecord record) {
                if (record == null || !isLoggable(record)) {
                    return;
                }
                Log.Level level = record.getLevel().intValue() >= Level.SEVERE.intValue() ? Log.Level.ERROR
                        : record.getLevel().intValue() >= Level.WARNING.intValue() ? Log.Level.WARN : Log.Level.INFO;
                String message = record.getMessage();
                if (message != null && record.getParameters() != null) {
                    try {
                        message = java.text.MessageFormat.format(message, record.getParameters());
                    } catch (IllegalArgumentException e) {
                        // keep the raw message
                    }
                }
                Log.write(level, "java", record.getLoggerName() + ": " + message, record.getThrown());
            }

            @Override
            public void flush() {
            }

            @Override
            public void close() {
            }
        });
    }
}
