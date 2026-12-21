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
import java.util.Locale;
import java.util.concurrent.TimeUnit;

/**
 * Registers the file type {@code .chronik} with Windows: own icon in Explorer, a double-click
 * opens the chronicle in FamilyTreeViewer.
 * <p>
 * GEDCOM files ({@code .ged}) are registered too, but more carefully, since they are a common format that another
 * genealogy program may already open: FamilyTreeViewer is always offered under "Open with", and only becomes the
 * program for a double-click if no other one is set for {@code .ged} yet.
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
    static final String GEDCOM_PROG_ID = "FamilyTreeViewer.Gedcom";
    private static final String CLASSES = "HKEY_CURRENT_USER\\Software\\Classes\\";
    private static final String EXTENSION_KEY = CLASSES + ".chronik";
    private static final String PROG_KEY = CLASSES + PROG_ID;
    private static final String GEDCOM_EXTENSION = ".ged";
    private static final String GEDCOM_EXTENSION_KEY = CLASSES + GEDCOM_EXTENSION;
    private static final String GEDCOM_PROG_KEY = CLASSES + GEDCOM_PROG_ID;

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

    /** Icon of .ged files: its own (like the chronicle's, with a blue "GED" stripe), else the program's. */
    private static String gedcomIcon(Path exe) {
        Path icon = exe.getParent().resolve("app").resolve("ged.ico");
        return Files.isRegularFile(icon) ? icon.toString() : exe + ",0";
    }

    /**
     * On startup: registers the file type if the setting asks for it and the entry is missing or
     * points to another program folder. Runs in the background; errors are ignored (the file
     * type is only a convenience).
     *
     * @param typeName       name of the chronicle file type that Explorer shows (in the UI language)
     * @param gedcomTypeName name of the GEDCOM file type that Explorer shows (in the UI language)
     */
    public static void ensureRegisteredInBackground(String typeName, String gedcomTypeName) {
        if (!isAvailable() || !AppSettings.isFileAssociationEnabled()) {
            return;
        }
        Background.run("Register file type", "app", "Registering .chronik failed (tried again at the next start)", () -> {
            String exe = executable().toString();
            // GEDCOM_PROG_KEY: installations from before .ged was registered (or before it had its own icon) get it
            // at their next start
            if (!exe.equals(AppSettings.getRegisteredExecutable()) || !keyExists(PROG_KEY)
                    || !defaultValue(GEDCOM_PROG_KEY + "\\DefaultIcon").contains(gedcomIcon(executable()))) {
                register(typeName, gedcomTypeName);
                Log.info("app", ".chronik and .ged registered for " + Log.path(executable()));
            } else {
                Log.debug("app", ".chronik registration is up to date");
            }
        });
    }

    /**
     * Registers {@code .chronik} with icon and open command for the running .exe, and {@code .ged} as described in
     * the class comment.
     *
     * @param typeName       name of the chronicle file type that Explorer shows (in the UI language)
     * @param gedcomTypeName name of the GEDCOM file type that Explorer shows (in the UI language)
     */
    public static void register(String typeName, String gedcomTypeName) throws IOException {
        Path exe = executable();
        if (exe == null) {
            throw new ProblemException(Problem.FILE_ASSOCIATION_ONLY_EXE);
        }
        // the user's own entry and the machine's (assoc only shows the latter); a choice the user made in
        // Windows ("Always use this app") wins over both anyway and is never touched
        boolean gedcomFree = isFreeOrOurs(defaultProgram(GEDCOM_EXTENSION_KEY))
                && isFreeOrOurs(machineProgram(GEDCOM_EXTENSION));
        importReg(registration(exe, icon(exe), gedcomIcon(exe), typeName, gedcomTypeName, gedcomFree));
        Log.info("app", gedcomFree ? ".ged opens with FamilyTreeViewer"
                : ".ged belongs to another program, FamilyTreeViewer only offered under 'Open with'");
        AppSettings.setRegisteredExecutable(exe.toString());
        refreshExplorer();
    }

    /**
     * The .reg content of {@link #register}.
     *
     * @param gedcomFree {@code true} if no other program opens {@code .ged} files: then FamilyTreeViewer does
     */
    static String registration(Path exe, Path icon, String gedcomIcon, String typeName, String gedcomTypeName,
                               boolean gedcomFree) {
        String command = quote("\"" + exe + "\" \"%1\"");
        StringBuilder reg = new StringBuilder("Windows Registry Editor Version 5.00\r\n\r\n")
                .append("[").append(EXTENSION_KEY).append("]\r\n")
                .append("@=").append(quote(PROG_ID)).append("\r\n\r\n")
                .append("[").append(PROG_KEY).append("]\r\n")
                .append("@=").append(quote(typeName)).append("\r\n\r\n")
                .append("[").append(PROG_KEY).append("\\DefaultIcon]\r\n")
                .append("@=").append(quote(icon.toString())).append("\r\n\r\n")
                .append("[").append(PROG_KEY).append("\\shell\\open\\command]\r\n")
                .append("@=").append(command).append("\r\n\r\n")
                // GEDCOM: own file type with its own icon, always listed under "Open with"
                .append("[").append(GEDCOM_PROG_KEY).append("]\r\n")
                .append("@=").append(quote(gedcomTypeName)).append("\r\n\r\n")
                .append("[").append(GEDCOM_PROG_KEY).append("\\DefaultIcon]\r\n")
                .append("@=").append(quote(gedcomIcon)).append("\r\n\r\n")
                .append("[").append(GEDCOM_PROG_KEY).append("\\shell\\open\\command]\r\n")
                .append("@=").append(command).append("\r\n\r\n")
                .append("[").append(GEDCOM_EXTENSION_KEY).append("\\OpenWithProgids]\r\n")
                .append(quote(GEDCOM_PROG_ID)).append("=\"\"\r\n");
        if (gedcomFree) {
            reg.append("\r\n[").append(GEDCOM_EXTENSION_KEY).append("]\r\n")
                    .append("@=").append(quote(GEDCOM_PROG_ID)).append("\r\n");
        }
        return reg.toString();
    }

    /**
     * Removes the registration again: {@code .chronik} if it points to FamilyTreeViewer, and only
     * FamilyTreeViewer's own entries of {@code .ged} (other programs' entries stay).
     */
    public static void unregister() throws IOException {
        importReg(removal(defaultValue(EXTENSION_KEY).contains(PROG_ID),
                defaultValue(GEDCOM_EXTENSION_KEY).contains(GEDCOM_PROG_ID)));
        AppSettings.setRegisteredExecutable(null);
        refreshExplorer();
    }

    /** The .reg content of {@link #unregister}. */
    static String removal(boolean chronikOurs, boolean gedcomOurs) {
        StringBuilder reg = new StringBuilder("Windows Registry Editor Version 5.00\r\n\r\n")
                .append("[-").append(PROG_KEY).append("]\r\n");
        if (chronikOurs) {
            reg.append("\r\n[-").append(EXTENSION_KEY).append("]\r\n");
        }
        reg.append("\r\n[-").append(GEDCOM_PROG_KEY).append("]\r\n")
                .append("\r\n[").append(GEDCOM_EXTENSION_KEY).append("\\OpenWithProgids]\r\n")
                .append(quote(GEDCOM_PROG_ID)).append("=-\r\n");
        if (gedcomOurs) {
            reg.append("\r\n[").append(GEDCOM_EXTENSION_KEY).append("]\r\n").append("@=-\r\n");
        }
        return reg.toString();
    }

    private static boolean isFreeOrOurs(String program) {
        return program.isEmpty() || program.equals(GEDCOM_PROG_ID);
    }

    /** The file type (ProgID) set as default value of a key, empty if it is not set. */
    private static String defaultProgram(String key) throws IOException {
        return registryText(defaultValue(key));
    }

    /**
     * The value of a {@code reg query /ve} output: the text after {@code REG_SZ}, empty if there is none or it is
     * Windows' "(value not set)" in any language (a ProgID never starts with a parenthesis).
     */
    static String registryText(String queryOutput) {
        for (String line : queryOutput.split("\\R")) {
            int type = line.indexOf("REG_SZ");
            if (type >= 0) {
                String value = line.substring(type + "REG_SZ".length()).trim();
                return value.startsWith("(") ? "" : value;
            }
        }
        return "";
    }

    /**
     * The file type (ProgID) the machine-wide entries give this extension, as {@code assoc} shows it; empty if
     * there is none.
     */
    private static String machineProgram(String extension) throws IOException {
        Process process = start(List.of("cmd.exe", "/c", "assoc", extension));
        String output = new String(process.getInputStream().readAllBytes(), StandardCharsets.ISO_8859_1).trim();
        if (waitFor(process) != 0 || !output.toLowerCase(Locale.ROOT).startsWith(extension + "=")) {
            return "";
        }
        return output.substring(extension.length() + 1).trim();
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
