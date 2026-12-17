package cjherm.familytreeviewer.windows;

import cjherm.familytreeviewer.background.Background;
import cjherm.familytreeviewer.config.AppSettings;
import cjherm.familytreeviewer.log.Log;
import cjherm.familytreeviewer.problem.Problem;
import cjherm.familytreeviewer.problem.ProblemException;

import java.io.IOException;
import java.nio.charset.StandardCharsets;
import java.nio.file.Files;
import java.nio.file.Path;
import java.util.List;
import java.util.concurrent.TimeUnit;

/**
 * Registers the file type {@code .chronik} with Windows: own icon in Explorer, a double-click
 * opens the chronicle in FamilyTreeViewer.
 * <p>
 * Registered for the current user only ({@code HKEY_CURRENT_USER\Software\Classes}, no
 * administrator rights needed), via {@code reg import} of a {@code .reg} file. This only works
 * when the program runs as the built {@code FamilyTreeViewer.exe} (jpackage then sets
 * {@code jpackage.app-path}); the icon lives in the program folder at {@code app/chronik.ico}.
 * The entry is renewed on every start in case the program folder was moved; it can be removed
 * again in the settings.
 */
public final class FileAssociation {

    static final String PROG_ID = "FamilyTreeViewer.Chronik";
    private static final String CLASSES = "HKEY_CURRENT_USER\\Software\\Classes\\";
    private static final String EXTENSION_KEY = CLASSES + ".chronik";
    private static final String PROG_KEY = CLASSES + PROG_ID;

    private FileAssociation() {
    }

    /** The running {@code .exe}, or {@code null} when started from Gradle or the IDE. */
    static Path executable() {
        String path = System.getProperty("jpackage.app-path");
        return path == null || path.isBlank() ? null : Path.of(path).toAbsolutePath();
    }

    /** {@code true} if registering is possible (built .exe with file icon). */
    public static boolean isAvailable() {
        Path exe = executable();
        return exe != null && Files.isRegularFile(icon(exe));
    }

    private static Path icon(Path exe) {
        return exe.getParent().resolve("app").resolve("chronik.ico");
    }

    /**
     * On startup: registers the file type if the setting asks for it and the entry is missing or
     * points to another program folder. Runs in the background; errors are ignored (the file
     * type is only a convenience).
     *
     * @param typeName name of the file type that Explorer shows (in the UI language)
     */
    public static void ensureRegisteredInBackground(String typeName) {
        if (!isAvailable() || !AppSettings.isFileAssociationEnabled()) {
            return;
        }
        Background.run("Register file type", "app", "Registering .chronik failed (tried again at the next start)", () -> {
            String exe = executable().toString();
            if (!exe.equals(AppSettings.getRegisteredExecutable()) || !keyExists(PROG_KEY)) {
                register(typeName);
                Log.info("app", ".chronik registered for " + Log.path(executable()));
            } else {
                Log.debug("app", ".chronik registration is up to date");
            }
        });
    }

    /**
     * Registers {@code .chronik} with icon and open command for the running .exe.
     *
     * @param typeName name of the file type that Explorer shows (in the UI language)
     */
    public static void register(String typeName) throws IOException {
        Path exe = executable();
        if (exe == null) {
            throw new ProblemException(Problem.FILE_ASSOCIATION_ONLY_EXE);
        }
        String reg = "Windows Registry Editor Version 5.00\r\n\r\n"
                + "[" + EXTENSION_KEY + "]\r\n"
                + "@=" + quote(PROG_ID) + "\r\n\r\n"
                + "[" + PROG_KEY + "]\r\n"
                + "@=" + quote(typeName) + "\r\n\r\n"
                + "[" + PROG_KEY + "\\DefaultIcon]\r\n"
                + "@=" + quote(icon(exe).toString()) + "\r\n\r\n"
                + "[" + PROG_KEY + "\\shell\\open\\command]\r\n"
                + "@=" + quote("\"" + exe + "\" \"%1\"") + "\r\n";
        importReg(reg);
        AppSettings.setRegisteredExecutable(exe.toString());
        refreshExplorer();
    }

    /** Removes the registration again (also {@code .chronik} if it points to FamilyTreeViewer). */
    public static void unregister() throws IOException {
        StringBuilder reg = new StringBuilder("Windows Registry Editor Version 5.00\r\n\r\n")
                .append("[-").append(PROG_KEY).append("]\r\n");
        if (defaultValue(EXTENSION_KEY).contains(PROG_ID)) {
            reg.append("\r\n[-").append(EXTENSION_KEY).append("]\r\n");
        }
        importReg(reg.toString());
        AppSettings.setRegisteredExecutable(null);
        refreshExplorer();
    }

    /** Value in a .reg file: in quotes, with {@code \} and {@code "} escaped. */
    static String quote(String value) {
        return "\"" + value.replace("\\", "\\\\").replace("\"", "\\\"") + "\"";
    }

    private static void importReg(String content) throws IOException {
        Path file = Files.createTempFile("FamilyTreeViewer-", ".reg");
        try {
            // .reg files in UTF-16 with BOM, so umlauts in paths survive
            Files.write(file, ("\uFEFF" + content).getBytes(StandardCharsets.UTF_16LE));
            int exit = run(List.of("reg.exe", "import", file.toString()));
            if (exit != 0) {
                throw new ProblemException(Problem.FILE_ASSOCIATION_REJECTED, exit);
            }
        } finally {
            Files.deleteIfExists(file);
        }
    }

    private static boolean keyExists(String key) throws IOException {
        return run(List.of("reg.exe", "query", key)) == 0;
    }

    /** Default value of a key as text of the {@code reg query} output, empty if it is missing. */
    private static String defaultValue(String key) throws IOException {
        Process process = start(List.of("reg.exe", "query", key, "/ve"));
        String output = new String(process.getInputStream().readAllBytes(), StandardCharsets.ISO_8859_1);
        return waitFor(process) == 0 ? output : "";
    }

    /** Makes Explorer show the new icons (as with the app icon). */
    private static void refreshExplorer() {
        try {
            run(List.of("ie4uinit.exe", "-show"));
        } catch (IOException e) {
            // cosmetic only: up to date after the next sign-in at the latest
            Log.debug("app", "Refreshing the Explorer icons failed: " + e);
        }
    }

    private static int run(List<String> command) throws IOException {
        Process process = start(command);
        process.getInputStream().readAllBytes();
        return waitFor(process);
    }

    private static Process start(List<String> command) throws IOException {
        return new ProcessBuilder(command).redirectErrorStream(true).start();
    }

    private static int waitFor(Process process) throws IOException {
        try {
            if (!process.waitFor(20, TimeUnit.SECONDS)) {
                process.destroyForcibly();
                throw new ProblemException(Problem.FILE_ASSOCIATION_TIMEOUT, process.info().command().orElse("reg.exe"));
            }
            return process.exitValue();
        } catch (InterruptedException e) {
            Thread.currentThread().interrupt();
            throw new ProblemException(Problem.INTERRUPTED, e);
        }
    }
}
