package de.familytreeviewer;

import java.io.IOException;
import java.nio.charset.StandardCharsets;
import java.nio.file.Files;
import java.nio.file.Path;
import java.util.List;
import java.util.concurrent.TimeUnit;

/**
 * Meldet den Dateityp {@code .chronik} bei Windows an: eigenes Symbol im Explorer, ein Doppelklick
 * öffnet die Chronik in FamilyTreeViewer.
 * <p>
 * Eingetragen wird nur für den angemeldeten Benutzer ({@code HKEY_CURRENT_USER\Software\Classes},
 * keine Administratorrechte nötig), per {@code reg import} einer {@code .reg}-Datei. Das geht nur,
 * wenn das Programm als gebaute {@code FamilyTreeViewer.exe} läuft (jpackage setzt dann
 * {@code jpackage.app-path}); das Symbol liegt im Programmordner unter {@code app/chronik.ico}.
 * Bei jedem Start wird der Eintrag erneuert, falls der Programmordner verschoben wurde; über die
 * Einstellungen lässt er sich wieder entfernen.
 */
public final class FileAssociation {

    static final String PROG_ID = "FamilyTreeViewer.Chronik";
    private static final String CLASSES = "HKEY_CURRENT_USER\\Software\\Classes\\";
    private static final String EXTENSION_KEY = CLASSES + ".chronik";
    private static final String PROG_KEY = CLASSES + PROG_ID;

    private FileAssociation() {
    }

    /** Die laufende {@code .exe}, oder {@code null} beim Start aus Gradle bzw. der Entwicklungsumgebung. */
    public static Path executable() {
        String path = System.getProperty("jpackage.app-path");
        return path == null || path.isBlank() ? null : Path.of(path).toAbsolutePath();
    }

    /** {@code true}, wenn die Anmeldung möglich ist (gebaute .exe mit Datei-Symbol). */
    public static boolean isAvailable() {
        Path exe = executable();
        return exe != null && Files.isRegularFile(icon(exe));
    }

    private static Path icon(Path exe) {
        return exe.getParent().resolve("app").resolve("chronik.ico");
    }

    /**
     * Beim Programmstart: meldet den Dateityp an, wenn die Einstellung es vorsieht und der Eintrag
     * fehlt oder auf einen anderen Programmordner zeigt. Läuft im Hintergrund; Fehler werden
     * ignoriert (der Dateityp ist nur eine Bequemlichkeit).
     */
    public static void ensureRegisteredInBackground() {
        if (!isAvailable() || !AppSettings.isFileAssociationEnabled()) {
            return;
        }
        Thread thread = new Thread(() -> {
            try {
                String exe = executable().toString();
                if (!exe.equals(AppSettings.getRegisteredExecutable()) || !keyExists(PROG_KEY)) {
                    register();
                }
            } catch (IOException | RuntimeException e) {
                // beim nächsten Start erneut versuchen
            }
        }, "Dateityp anmelden");
        thread.setDaemon(true);
        thread.start();
    }

    /** Meldet {@code .chronik} mit Symbol und Öffnen-Befehl für die laufende .exe an. */
    public static void register() throws IOException {
        Path exe = executable();
        if (exe == null) {
            throw new IOException("Nur in der gebauten FamilyTreeViewer.exe möglich.");
        }
        String reg = "Windows Registry Editor Version 5.00\r\n\r\n"
                + "[" + EXTENSION_KEY + "]\r\n"
                + "@=" + quote(PROG_ID) + "\r\n\r\n"
                + "[" + PROG_KEY + "]\r\n"
                + "@=" + quote("FamilyTreeViewer-Chronik") + "\r\n\r\n"
                + "[" + PROG_KEY + "\\DefaultIcon]\r\n"
                + "@=" + quote(icon(exe).toString()) + "\r\n\r\n"
                + "[" + PROG_KEY + "\\shell\\open\\command]\r\n"
                + "@=" + quote("\"" + exe + "\" \"%1\"") + "\r\n";
        importReg(reg);
        AppSettings.setRegisteredExecutable(exe.toString());
        refreshExplorer();
    }

    /** Entfernt die Anmeldung wieder (auch {@code .chronik}, sofern es auf FamilyTreeViewer zeigt). */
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

    /** Wert in einer .reg-Datei: in Anführungszeichen, {@code \} und {@code "} maskiert. */
    static String quote(String value) {
        return "\"" + value.replace("\\", "\\\\").replace("\"", "\\\"") + "\"";
    }

    private static void importReg(String content) throws IOException {
        Path file = Files.createTempFile("FamilyTreeViewer-", ".reg");
        try {
            // .reg-Dateien in UTF-16 mit BOM, damit Umlaute in Pfaden erhalten bleiben
            Files.write(file, ("\uFEFF" + content).getBytes(StandardCharsets.UTF_16LE));
            int exit = run(List.of("reg.exe", "import", file.toString()));
            if (exit != 0) {
                throw new IOException("Windows hat die Änderung abgelehnt (reg import, Code " + exit + ").");
            }
        } finally {
            Files.deleteIfExists(file);
        }
    }

    private static boolean keyExists(String key) throws IOException {
        return run(List.of("reg.exe", "query", key)) == 0;
    }

    /** Standardwert eines Schlüssels als Text der Ausgabe von {@code reg query}, leer wenn er fehlt. */
    private static String defaultValue(String key) throws IOException {
        Process process = start(List.of("reg.exe", "query", key, "/ve"));
        String output = new String(process.getInputStream().readAllBytes(), StandardCharsets.ISO_8859_1);
        return waitFor(process) == 0 ? output : "";
    }

    /** Sorgt dafür, dass der Explorer die neuen Symbole zeigt (wie beim App-Icon). */
    private static void refreshExplorer() {
        try {
            run(List.of("ie4uinit.exe", "-show"));
        } catch (IOException e) {
            // nur kosmetisch: spätestens nach einer Neuanmeldung aktuell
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
                throw new IOException("Zeitüberschreitung bei " + process.info().command().orElse("reg.exe"));
            }
            return process.exitValue();
        } catch (InterruptedException e) {
            Thread.currentThread().interrupt();
            throw new IOException("Abgebrochen", e);
        }
    }
}
