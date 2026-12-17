package cjherm.familytreeviewer.log;

import java.io.IOException;
import java.io.PrintWriter;
import java.io.StringWriter;
import java.io.Writer;
import java.nio.charset.StandardCharsets;
import java.nio.file.Files;
import java.nio.file.Path;
import java.nio.file.StandardOpenOption;
import java.time.LocalTime;
import java.time.format.DateTimeFormatter;
import java.util.Locale;

/**
 * The program's log: one line per entry in the log file of this start ({@link LogFiles}).
 * <pre>
 * 23:22:13.456 INFO  [FX]        file     Opened familie.chronik: 11 persons, 412 ms
 * 23:22:20.031 ERROR [Map tiles] map      Tile failed
 *     java.io.IOException: …
 * </pre>
 * Every entry is flushed at once, so the last lines before a crash are on disk. A file stops
 * growing at {@link #MAX_BYTES} (a repeating error must not fill the disk).
 * <p>
 * <b>No personal data</b>: names, dates, places and notes of persons never go into the log, only
 * IDs (e.g. {@code @I12@}) and counts; paths are shortened with {@link #path(Path)}. The log is
 * meant to be sent to the developer.
 * <p>
 * Logging never throws and never stops the program; without an open file nothing is written.
 */
public final class Log {

    /** Importance of an entry; DEBUG is only written with detailed logging. */
    public enum Level { DEBUG, INFO, WARN, ERROR }

    /** Last line of a log whose program ended normally (see {@link LogFiles#previousRunEndedNormally}). */
    static final String END_MARKER = "=== Program ended normally ===";
    static final long MAX_BYTES = 10L * 1024 * 1024;

    private static final DateTimeFormatter TIME = DateTimeFormatter.ofPattern("HH:mm:ss.SSS");

    // Static on purpose: logging must work from the first line of Launcher.main and from any thread,
    // before anything could be handed over to the classes that log.
    private static Writer writer;
    private static long written;
    private static volatile boolean debug = true;

    private Log() {
    }

    /** Opens {@code file} for appending; afterwards entries are written to it. */
    static synchronized void open(Path file) {
        close(false);
        try {
            writer = Files.newBufferedWriter(file, StandardCharsets.UTF_8,
                    StandardOpenOption.CREATE, StandardOpenOption.APPEND);
            written = Files.size(file);
        } catch (IOException | RuntimeException e) {
            writer = null;
        }
    }

    /** Ends the log of a normal program end: the marker shows the next start that nothing went wrong. */
    public static synchronized void close() {
        close(true);
    }

    private static void close(boolean normalEnd) {
        if (writer == null) {
            return;
        }
        try {
            if (normalEnd) {
                writer.write(END_MARKER + System.lineSeparator());
            }
            writer.close();
        } catch (IOException e) {
            // nothing left to report to
        }
        writer = null;
    }

    /** Detailed logging: also DEBUG entries (setting "Detailed logging", on by default). */
    public static void setDebug(boolean on) {
        debug = on;
    }

    public static boolean isDebug() {
        return debug;
    }

    public static void debug(String area, String message) {
        if (debug) {
            write(Level.DEBUG, area, message, null);
        }
    }

    public static void info(String area, String message) {
        write(Level.INFO, area, message, null);
    }

    public static void warn(String area, String message) {
        write(Level.WARN, area, message, null);
    }

    public static void warn(String area, String message, Throwable error) {
        write(Level.WARN, area, message, error);
    }

    public static void error(String area, String message, Throwable error) {
        write(Level.ERROR, area, message, error);
    }

    /** Writes one entry; {@code error} (optional) with its complete stack trace. */
    public static void write(Level level, String area, String message, Throwable error) {
        if (level == Level.DEBUG && !debug) {
            return;
        }
        // also error messages and stack traces may contain paths: no user name anywhere in the log
        String text = withoutUserName(format(LocalTime.now(), level, Thread.currentThread().getName(), area, message, error));
        synchronized (Log.class) {
            if (writer == null) {
                return;
            }
            try {
                if (written + text.length() > MAX_BYTES) {
                    String stop = "Log file limit of " + MAX_BYTES / (1024 * 1024)
                            + " MB reached: nothing more is written until the next start." + System.lineSeparator();
                    writer.write(stop);
                    writer.flush();
                    writer.close();
                    writer = null;
                    return;
                }
                writer.write(text);
                writer.flush();
                written += text.getBytes(StandardCharsets.UTF_8).length;
            } catch (IOException e) {
                writer = null; // disk full or the like: stop logging, keep the program running
            }
        }
    }

    /** One entry as text; further lines of the message and the stack trace are indented. */
    static String format(LocalTime time, Level level, String thread, String area, String message, Throwable error) {
        String nl = System.lineSeparator();
        StringBuilder text = new StringBuilder();
        text.append(TIME.format(time)).append(' ')
                .append(String.format(Locale.ROOT, "%-5s [%s] %-8s ", level, shortThread(thread), area));
        text.append(indent(message == null ? "" : message.strip(), nl));
        text.append(nl);
        if (error != null) {
            StringWriter trace = new StringWriter();
            error.printStackTrace(new PrintWriter(trace));
            text.append("    ").append(indent(trace.toString().strip(), nl)).append(nl);
        }
        return text.toString();
    }

    private static String indent(String text, String nl) {
        return text.replace("\r\n", "\n").replace("\n", nl + "    ");
    }

    private static String shortThread(String name) {
        return "JavaFX Application Thread".equals(name) ? "FX" : name;
    }

    /** A path without the Windows user name: the user folder becomes {@code %USERPROFILE%}. */
    public static String path(Path path) {
        return path == null ? "-" : withoutUserName(path.toAbsolutePath().toString());
    }

    /** Text with every occurrence of the user folder replaced by {@code %USERPROFILE%}. */
    public static String withoutUserName(String text) {
        String home = System.getProperty("user.home");
        if (text == null || home == null || home.isBlank()) {
            return text;
        }
        return java.util.regex.Pattern.compile(java.util.regex.Pattern.quote(home), java.util.regex.Pattern.CASE_INSENSITIVE)
                .matcher(text).replaceAll(java.util.regex.Matcher.quoteReplacement("%USERPROFILE%"));
    }

    /** Milliseconds since {@code startNanos} (from {@link System#nanoTime()}), for "… in 412 ms". */
    public static long millisSince(long startNanos) {
        return (System.nanoTime() - startNanos) / 1_000_000;
    }
}
