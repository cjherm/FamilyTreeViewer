package cjherm.familytreeviewer.config;

import java.io.IOException;
import java.io.InputStream;
import java.time.Instant;
import java.time.format.DateTimeParseException;
import java.util.Properties;

/**
 * Version and build time of the program, written by the Gradle task {@code generateVersionInfo}
 * into {@code version.properties}. The version comes from {@code build.gradle.kts}; a release
 * on GitHub has the tag {@code v<version>}.
 */
public final class AppVersion {

    private static final Properties INFO = load();

    private AppVersion() {
    }

    /** E.g. {@code 1.0.0}; {@code 0.0.0} if the version file is missing. */
    public static String version() {
        return INFO.getProperty("version", "0.0.0");
    }

    /** When this program was built, or {@code null} if unknown. */
    public static Instant built() {
        try {
            String value = INFO.getProperty("built");
            return value == null ? null : Instant.parse(value);
        } catch (DateTimeParseException e) {
            return null;
        }
    }

    /**
     * Compares two versions part by part as numbers ({@code 1.10.0 > 1.9.2}); a leading
     * {@code v} and non-numeric parts are ignored.
     *
     * @return negative, zero or positive like {@link Comparable#compareTo}
     */
    public static int compare(String a, String b) {
        int[] x = parts(a);
        int[] y = parts(b);
        for (int i = 0; i < Math.max(x.length, y.length); i++) {
            int left = i < x.length ? x[i] : 0;
            int right = i < y.length ? y[i] : 0;
            if (left != right) {
                return Integer.compare(left, right);
            }
        }
        return 0;
    }

    private static int[] parts(String version) {
        String plain = version.strip();
        if (plain.startsWith("v") || plain.startsWith("V")) {
            plain = plain.substring(1);
        }
        String[] parts = plain.split("\\.");
        int[] result = new int[parts.length];
        for (int i = 0; i < parts.length; i++) {
            String digits = parts[i].replaceAll("\\D.*$", "");
            try {
                result[i] = digits.isEmpty() ? 0 : Integer.parseInt(digits);
            } catch (NumberFormatException e) {
                result[i] = 0;
            }
        }
        return result;
    }

    private static Properties load() {
        Properties properties = new Properties();
        try (InputStream in = AppVersion.class.getResourceAsStream("/cjherm/familytreeviewer/version.properties")) {
            if (in != null) {
                properties.load(in);
            }
        } catch (IOException e) {
            // unknown version
        }
        return properties;
    }
}
