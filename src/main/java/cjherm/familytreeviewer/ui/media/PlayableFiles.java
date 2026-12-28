package cjherm.familytreeviewer.ui.media;

import cjherm.familytreeviewer.log.Log;
import cjherm.familytreeviewer.model.MediaType;

import java.io.IOException;
import java.nio.file.Files;
import java.nio.file.Path;
import java.util.HashMap;
import java.util.Map;
import java.util.Optional;

/**
 * JavaFX refuses QuickTime films ({@code .mov}) because of their name, although it plays what is inside many of them
 * (H.264, like in MP4). So the player gets the same file under the name {@code .mp4}: a hard link in the temp folder,
 * or a copy if the film is on another drive. Both are deleted when the program ends; the film itself stays untouched.
 */
final class PlayableFiles {

    /** Larger films on another drive are not copied; they open with the default program. */
    private static final long MAX_COPY = 500L * 1024 * 1024;

    private static final Map<Path, Path> ALIASES = new HashMap<>();
    private static Path folder;

    private PlayableFiles() {
    }

    /** {@code true} if the player needs the file from {@link #alias} instead of the original. */
    static boolean needsAlias(String file) {
        return MediaType.extension(file).equals(".mov");
    }

    /**
     * The film under a name JavaFX accepts. May copy a large file: call it in the background.
     *
     * @param mayCopy {@code false} if only a link is worth it (preview pictures)
     * @return empty if it would have to be copied, but may not or is too large
     */
    static synchronized Optional<Path> alias(Path film, boolean mayCopy) throws IOException {
        Path known = ALIASES.get(film);
        if (known != null && Files.exists(known)) {
            return Optional.of(known);
        }
        if (folder == null) {
            folder = Files.createTempDirectory("FamilyTreeViewer-film");
            folder.toFile().deleteOnExit();
        }
        Path alias = folder.resolve(ALIASES.size() + 1 + ".mp4");
        alias.toFile().deleteOnExit();
        try {
            Files.createLink(alias, film);
        } catch (IOException | UnsupportedOperationException e) {
            if (!mayCopy || Files.size(film) > MAX_COPY) {
                Log.debug("media", "No link to a .mov file: " + e.getClass().getSimpleName());
                return Optional.empty();
            }
            Files.copy(film, alias);
        }
        ALIASES.put(film, alias);
        return Optional.of(alias);
    }
}
