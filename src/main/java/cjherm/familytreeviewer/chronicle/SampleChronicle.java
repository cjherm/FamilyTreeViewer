package cjherm.familytreeviewer.chronicle;

import java.io.IOException;
import java.nio.file.Files;
import java.nio.file.Path;
import java.util.List;
import java.util.Optional;
import java.util.stream.Stream;

/**
 * The sample chronicle shipped with the program: a made-up family for trying everything out. It lies in the folder
 * {@code sample} next to the .exe; the user always works on a copy among the other chronicles, so the original stays
 * intact. Deleting the copy's folder is enough to get a fresh one.
 */
public final class SampleChronicle {

    /** Name of the copy (folder and file); English in every language, like the folders {@code Media} and {@code Backups}. */
    public static final String NAME = "Sample_Chronicle";
    /** Fixed ID of the sample ({@code _FTV_ID} in its header). */
    public static final String CHRONICLE_ID = "sample-chronicle";
    /** Person shown when the sample is opened for the first time: has a portrait, photos and relatives on all sides. */
    public static final String START_PERSON = "@I6@";
    /** For Gradle and tests: another folder instead of {@code sample} next to the .exe. */
    static final String FOLDER_PROPERTY = "familytreeviewer.sample";
    private static final String FOLDER = "sample";

    private SampleChronicle() {
    }

    /** The shipped original, or empty if there is none (e.g. started from the IDE). */
    public static Optional<Path> original() {
        String configured = System.getProperty(FOLDER_PROPERTY);
        String exe = System.getProperty("jpackage.app-path");
        Path folder;
        if (configured != null && !configured.isBlank()) {
            folder = Path.of(configured);
        } else if (exe != null && !exe.isBlank()) {
            folder = Path.of(exe).toAbsolutePath().resolveSibling(FOLDER);
        } else {
            return Optional.empty();
        }
        Path file = folder.resolve(NAME + ChronicleDocument.CHRONICLE_EXTENSION);
        return Files.isRegularFile(file) ? Optional.of(file) : Optional.empty();
    }

    /**
     * The user's copy; made now if there is none yet. An existing one is never changed.
     *
     * @param original the shipped file (see {@link #original})
     * @param base     the folder of all chronicles
     */
    public static Path copy(Path original, Path base) throws IOException {
        Path target = ChronicleName.file(base, NAME);
        if (Files.exists(target)) {
            return target;
        }
        Path source = original.toAbsolutePath().getParent();
        List<Path> files;
        try (Stream<Path> all = Files.walk(source)) {
            files = all.filter(Files::isRegularFile).filter(f -> !f.equals(original.toAbsolutePath())).toList();
        }
        for (Path file : files) {
            copyIfMissing(file, target.getParent().resolve(source.relativize(file)));
        }
        // the chronicle itself last: if copying fails before, the next try starts again
        copyIfMissing(original, target);
        return target;
    }

    private static void copyIfMissing(Path source, Path target) throws IOException {
        Files.createDirectories(target.getParent());
        if (!Files.exists(target)) {
            Files.copy(source, target);
        }
    }
}
