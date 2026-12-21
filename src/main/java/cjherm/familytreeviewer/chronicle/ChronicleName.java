package cjherm.familytreeviewer.chronicle;

import java.nio.file.Files;
import java.nio.file.Path;
import java.util.Locale;
import java.util.Optional;
import java.util.Set;
import java.util.regex.Pattern;

/**
 * The name of a chronicle and where it lives (user's concept 2026-12-21): every chronicle has a name such as
 * {@code MeineChronik1}, which is its folder and its file name: {@code Documents\FamilyTreeViewer\MeineChronik1\
 * MeineChronik1.chronik}. The name must be usable as a Windows file and folder name and has no spaces.
 * <p>
 * Chronicles saved elsewhere before (or opened from anywhere) keep working where they are; only creating one and
 * "save as" use this place.
 */
public final class ChronicleName {

    /** Longest name, so the path stays far below Windows' limit of 260 characters. */
    public static final int MAX_LENGTH = 60;
    /** For tests: another folder instead of {@code Documents\FamilyTreeViewer}. */
    static final String BASE_PROPERTY = "familytreeviewer.chronicles";

    /** Characters Windows does not allow in file names, whitespace, and control characters. */
    private static final Pattern INVALID = Pattern.compile("[\\\\/:*?\"<>|\\s\\p{Cntrl}]");
    /** Names Windows reserves for devices, also with an extension ({@code CON.txt}). */
    private static final Set<String> RESERVED = Set.of("CON", "PRN", "AUX", "NUL",
            "COM1", "COM2", "COM3", "COM4", "COM5", "COM6", "COM7", "COM8", "COM9",
            "LPT1", "LPT2", "LPT3", "LPT4", "LPT5", "LPT6", "LPT7", "LPT8", "LPT9");

    /** Why a name cannot be used. */
    public enum Problem {
        /** Nothing entered. */
        EMPTY,
        /** Spaces or characters Windows does not allow ({@code \ / : * ? " < > |}). */
        INVALID_CHARACTERS,
        /** Windows drops a dot at the end. */
        TRAILING_DOT,
        /** A device name such as {@code CON} or {@code COM1}. */
        RESERVED,
        /** Longer than {@link #MAX_LENGTH}. */
        TOO_LONG,
        /** Its folder exists already. */
        EXISTS
    }

    private ChronicleName() {
    }

    /**
     * Checks a name entered by the user.
     *
     * @param base the folder of all chronicles (see {@link #baseFolder})
     * @return the first problem, or empty if the name can be used
     */
    public static Optional<Problem> check(String name, Path base) {
        if (name == null || name.isEmpty()) {
            return Optional.of(Problem.EMPTY);
        }
        if (INVALID.matcher(name).find()) {
            return Optional.of(Problem.INVALID_CHARACTERS);
        }
        if (name.endsWith(".")) {
            return Optional.of(Problem.TRAILING_DOT);
        }
        int dot = name.indexOf('.');
        if (RESERVED.contains((dot < 0 ? name : name.substring(0, dot)).toUpperCase(Locale.ROOT))) {
            return Optional.of(Problem.RESERVED);
        }
        if (name.length() > MAX_LENGTH) {
            return Optional.of(Problem.TOO_LONG);
        }
        if (Files.exists(folder(base, name))) {
            return Optional.of(Problem.EXISTS); // Windows compares names without case, so "meinechronik" too
        }
        return Optional.empty();
    }

    /**
     * The folder of all chronicles: {@code FamilyTreeViewer} in the user's documents (or the system property
     * {@link #BASE_PROPERTY}).
     */
    public static Path baseFolder(Path documents) {
        String configured = System.getProperty(BASE_PROPERTY);
        if (configured != null && !configured.isBlank()) {
            return Path.of(configured);
        }
        return documents.resolve("FamilyTreeViewer");
    }

    /** The folder of a chronicle. */
    public static Path folder(Path base, String name) {
        return base.resolve(name);
    }

    /** The chronicle file: {@code <base>\<name>\<name>.chronik}. */
    public static Path file(Path base, String name) {
        return folder(base, name).resolve(name + ChronicleDocument.CHRONICLE_EXTENSION);
    }

    /**
     * A name suggested from a file name (e.g. of an imported GEDCOM file): without extension, spaces become
     * {@code _}, characters Windows does not allow are left out; empty if nothing usable remains.
     */
    public static String suggest(String fileName) {
        if (fileName == null) {
            return "";
        }
        int dot = fileName.lastIndexOf('.');
        String name = dot > 0 ? fileName.substring(0, dot) : fileName;
        name = name.strip().replaceAll("\\s+", "_");
        name = INVALID.matcher(name).replaceAll("");
        name = name.replaceAll("\\.+$", "");
        return name.length() > MAX_LENGTH ? name.substring(0, MAX_LENGTH) : name;
    }
}
