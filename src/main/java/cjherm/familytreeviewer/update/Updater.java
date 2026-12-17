package cjherm.familytreeviewer.update;

import cjherm.familytreeviewer.chronicle.ChronicleArchive;
import cjherm.familytreeviewer.config.AppVersion;
import cjherm.familytreeviewer.log.Log;
import cjherm.familytreeviewer.net.Http;
import cjherm.familytreeviewer.problem.Problem;
import cjherm.familytreeviewer.problem.ProblemException;

import java.io.IOException;
import java.io.InputStream;
import java.io.OutputStream;
import java.net.URI;
import java.net.http.HttpRequest;
import java.net.http.HttpResponse;
import java.nio.charset.StandardCharsets;
import java.nio.file.Files;
import java.nio.file.Path;
import java.nio.file.StandardCopyOption;
import java.security.DigestInputStream;
import java.security.MessageDigest;
import java.security.NoSuchAlgorithmException;
import java.time.Duration;
import java.util.Comparator;
import java.util.HexFormat;
import java.util.List;
import java.util.Locale;
import java.util.Optional;
import java.util.stream.Stream;

/**
 * Updates the program from the releases on GitHub.
 * <ol>
 * <li>{@link #latest()} asks GitHub for the newest release.</li>
 * <li>{@link #download} loads its ZIP into the work folder, checks the SHA-256 checksum and
 *     unpacks it.</li>
 * <li>{@link #install} starts the script {@code update.ps1}; the program then exits. The script
 *     waits until it has ended, renames the program folder to a backup, copies the new version in
 *     its place (keeping language files copied into {@code texts} by hand), restores the backup on
 *     failure and starts the program again.</li>
 * <li>At the next start, {@link #takeResult()} reports how it went.</li>
 * </ol>
 * Only possible in the built program ({@code FamilyTreeViewer.exe}), see {@link #isAvailable()}.
 */
public final class Updater {

    /** GitHub API address of the newest release. */
    static final String LATEST_URL = "https://api.github.com/repos/cjherm/FamilyTreeViewer/releases/latest";
    /** Other address of the newest release (for tests with a local server; then HTTP is allowed too). */
    static final String URL_PROPERTY = "familytreeviewer.updateUrl";
    /** Other work folder (for tests). */
    static final String WORK_PROPERTY = "familytreeviewer.update";

    private static final String EXE_NAME = "FamilyTreeViewer.exe";
    private static final String SCRIPT = "update.ps1";
    private static final String RESULT = "result.txt";
    private static final String DOWNLOAD = "download.zip";
    private static final String UNPACKED = "new";
    private static final int BUFFER = 64 * 1024;

    /** Progress of a download; also asked whether the user cancelled. */
    public interface Progress {
        void update(long done, long total);

        boolean cancelled();
    }

    /** A downloaded and unpacked version, ready to be installed. */
    public record Staged(Path directory, String version) {
    }

    /** How the last update went: {@code ok}, the version and an error message if it failed. */
    public record Result(boolean ok, String version, String message) {
    }

    private Updater() {
    }

    /** The folder of the running {@code .exe}, or {@code null} when started from Gradle or the IDE. */
    static Path programDirectory() {
        String exe = System.getProperty("jpackage.app-path");
        if (exe == null || exe.isBlank()) {
            return null;
        }
        return Path.of(exe).toAbsolutePath().getParent();
    }

    /** {@code true} if the program can update itself (it runs as the built {@code .exe}). */
    public static boolean isAvailable() {
        return programDirectory() != null;
    }

    /** Asks GitHub for the newest release. */
    public static Release latest() throws IOException {
        String configured = System.getProperty(URL_PROPERTY);
        boolean test = configured != null && !configured.isBlank();
        HttpRequest request = HttpRequest.newBuilder(URI.create(test ? configured : LATEST_URL))
                .header("User-Agent", Http.USER_AGENT)
                .header("Accept", "application/vnd.github+json")
                .timeout(Duration.ofSeconds(20))
                .GET()
                .build();
        HttpResponse<String> response = send(request, HttpResponse.BodyHandlers.ofString(StandardCharsets.UTF_8));
        if (response.statusCode() == 404) {
            throw new ProblemException(Problem.UPDATE_NO_RELEASE);
        }
        if (response.statusCode() != 200) {
            throw new ProblemException(Problem.UPDATE_HTTP_ERROR, response.statusCode());
        }
        return Release.fromJson(response.body(), !test);
    }

    /** {@code true} if {@code release} is newer than the running program. */
    public static boolean isNewer(Release release) {
        return AppVersion.compare(release.version(), AppVersion.version()) > 0;
    }

    /**
     * Downloads the release, checks its checksum and unpacks it into the work folder.
     *
     * @return the unpacked program folder, or {@code null} if the user cancelled
     */
    public static Staged download(Release release, Progress progress) throws IOException {
        Path work = workDirectory();
        deleteRecursively(work.resolve(UNPACKED));
        Files.createDirectories(work);
        String expected = expectedChecksum(release.checksum());
        Path zip = work.resolve(DOWNLOAD);
        String actual;
        try {
            actual = downloadTo(release, zip, progress);
            if (actual == null) {
                Files.deleteIfExists(zip);
                return null;
            }
        } catch (IOException e) {
            Files.deleteIfExists(zip);
            throw e;
        }
        if (!actual.equals(expected)) {
            Files.deleteIfExists(zip);
            throw new ProblemException(Problem.UPDATE_CHECKSUM_MISMATCH);
        }
        Path unpacked = work.resolve(UNPACKED);
        try {
            ChronicleArchive.extract(zip, unpacked);
        } catch (IOException e) {
            throw new ProblemException(Problem.UPDATE_BAD_ARCHIVE, e);
        } finally {
            Files.deleteIfExists(zip);
        }
        Path program = findProgram(unpacked);
        if (program == null) {
            throw new ProblemException(Problem.UPDATE_BAD_ARCHIVE);
        }
        return new Staged(program, release.version());
    }

    /**
     * Starts the script that replaces the program folder with {@code staged} once this program has
     * ended. The caller must exit the program right afterwards.
     */
    public static void install(Staged staged) throws IOException {
        Path program = programDirectory();
        if (program == null) {
            throw new ProblemException(Problem.UPDATES_UNAVAILABLE);
        }
        Path work = workDirectory();
        Path script = work.resolve(SCRIPT);
        try (InputStream in = Updater.class.getResourceAsStream(SCRIPT)) {
            if (in == null) {
                throw new IOException("Missing resource " + SCRIPT);
            }
            Files.copy(in, script, StandardCopyOption.REPLACE_EXISTING);
        }
        Files.deleteIfExists(work.resolve(RESULT));
        new ProcessBuilder(List.of("powershell.exe", "-NoProfile", "-ExecutionPolicy", "Bypass",
                "-WindowStyle", "Hidden", "-File", script.toString(),
                "-AppDir", program.toString(),
                "-NewDir", staged.directory().toString(),
                "-Version", staged.version(),
                "-ResultFile", work.resolve(RESULT).toString()))
                .directory(work.toFile())
                .redirectOutput(ProcessBuilder.Redirect.DISCARD)
                .redirectError(ProcessBuilder.Redirect.DISCARD)
                .start();
    }

    /**
     * The result of the update that ran before this start, if any; it is reported only once.
     * Also removes leftovers of downloads.
     */
    public static Optional<Result> takeResult() {
        Path work = workDirectory();
        Path file = work.resolve(RESULT);
        Optional<Result> result = Optional.empty();
        try {
            if (Files.isRegularFile(file)) {
                List<String> lines = Files.readAllLines(file, StandardCharsets.UTF_8).stream()
                        .map(l -> l.replace("﻿", "").strip()).toList();
                if (!lines.isEmpty()) {
                    String version = lines.size() > 1 ? lines.get(1) : "";
                    String message = lines.size() > 2 ? String.join("\n", lines.subList(2, lines.size())).strip() : "";
                    result = Optional.of(new Result(lines.get(0).equals("ok"), version, message));
                }
                deleteSoon(file);
            }
            deleteRecursively(work.resolve(UNPACKED));
            Files.deleteIfExists(work.resolve(DOWNLOAD));
        } catch (IOException | RuntimeException e) {
            // leftovers are removed next time
            Log.debug("update", "Update leftovers not removed: " + e);
        }
        return result;
    }

    /** {@code %LOCALAPPDATA%/FamilyTreeViewer/update} (or the system property {@link #WORK_PROPERTY}). */
    static Path workDirectory() {
        String configured = System.getProperty(WORK_PROPERTY);
        if (configured != null && !configured.isBlank()) {
            return Path.of(configured);
        }
        String localAppData = System.getenv("LOCALAPPDATA");
        Path base = localAppData != null && !localAppData.isBlank()
                ? Path.of(localAppData) : Path.of(System.getProperty("user.home"), "AppData", "Local");
        return base.resolve("FamilyTreeViewer").resolve("update");
    }

    /** The folder containing {@code FamilyTreeViewer.exe}: the unpacked folder itself or one level below. */
    static Path findProgram(Path unpacked) throws IOException {
        if (Files.isRegularFile(unpacked.resolve(EXE_NAME))) {
            return unpacked;
        }
        try (Stream<Path> children = Files.list(unpacked)) {
            for (Path child : children.filter(Files::isDirectory).toList()) {
                if (Files.isRegularFile(child.resolve(EXE_NAME))) {
                    return child;
                }
            }
        }
        return null;
    }

    /** Hex checksum from a {@code .sha256} file ({@code <hash>  <file name>}). */
    static String parseChecksum(String text) throws IOException {
        String first = text.replace("﻿", "").strip().split("\\s+")[0].toLowerCase(Locale.ROOT);
        if (!first.matches("[0-9a-f]{64}")) {
            throw new ProblemException(Problem.UPDATE_BAD_ANSWER);
        }
        return first;
    }

    private static String expectedChecksum(URI uri) throws IOException {
        HttpRequest request = HttpRequest.newBuilder(uri)
                .header("User-Agent", Http.USER_AGENT)
                .timeout(Duration.ofSeconds(30))
                .GET()
                .build();
        HttpResponse<String> response = send(request, HttpResponse.BodyHandlers.ofString(StandardCharsets.UTF_8));
        if (response.statusCode() != 200) {
            throw new ProblemException(Problem.UPDATE_HTTP_ERROR, response.statusCode());
        }
        return parseChecksum(response.body());
    }

    /** Downloads into {@code target}; returns the SHA-256 checksum, or {@code null} if cancelled. */
    private static String downloadTo(Release release, Path target, Progress progress) throws IOException {
        HttpRequest request = HttpRequest.newBuilder(release.zip())
                .header("User-Agent", Http.USER_AGENT)
                .GET()
                .build();
        HttpResponse<InputStream> response = send(request, HttpResponse.BodyHandlers.ofInputStream());
        MessageDigest digest;
        try {
            digest = MessageDigest.getInstance("SHA-256");
        } catch (NoSuchAlgorithmException e) {
            throw new IllegalStateException(e);
        }
        try (InputStream body = response.body();
             InputStream in = new DigestInputStream(body, digest);
             OutputStream out = Files.newOutputStream(target)) {
            if (response.statusCode() != 200) {
                throw new ProblemException(Problem.UPDATE_HTTP_ERROR, response.statusCode());
            }
            long total = response.headers().firstValueAsLong("Content-Length").orElse(release.size());
            byte[] buffer = new byte[BUFFER];
            long done = 0;
            int read;
            progress.update(0, total);
            while ((read = in.read(buffer)) >= 0) {
                if (progress.cancelled()) {
                    return null;
                }
                out.write(buffer, 0, read);
                done += read;
                progress.update(done, total);
            }
        }
        return HexFormat.of().formatHex(digest.digest());
    }

    private static <T> HttpResponse<T> send(HttpRequest request, HttpResponse.BodyHandler<T> handler) throws IOException {
        return Http.send(Http.Feature.UPDATES, request, handler);
    }

    /** Deletes a file just written by the script; virus scanners may lock it for a moment. */
    private static void deleteSoon(Path file) throws IOException {
        for (int attempt = 1; ; attempt++) {
            try {
                Files.deleteIfExists(file);
                return;
            } catch (IOException e) {
                if (attempt >= 10) {
                    throw e;
                }
                try {
                    Thread.sleep(200);
                } catch (InterruptedException interrupted) {
                    Thread.currentThread().interrupt();
                    throw e;
                }
            }
        }
    }

    static void deleteRecursively(Path dir) throws IOException {
        if (!Files.exists(dir)) {
            return;
        }
        try (Stream<Path> files = Files.walk(dir)) {
            for (Path p : files.sorted(Comparator.reverseOrder()).toList()) {
                Files.deleteIfExists(p);
            }
        }
    }
}
