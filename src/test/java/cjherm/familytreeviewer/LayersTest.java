package cjherm.familytreeviewer;

import org.junit.jupiter.api.Test;

import java.io.IOException;
import java.nio.file.Files;
import java.nio.file.Path;
import java.util.ArrayList;
import java.util.List;
import java.util.stream.Stream;

import static org.junit.jupiter.api.Assertions.assertEquals;

/**
 * The lower layers (file formats and model) must not depend on the UI, the settings or the texts:
 * they only report facts and problems, the UI turns them into texts. In the UI only the main window and the
 * settings dialog read the settings; the views get what they need through their constructors.
 */
class LayersTest {

    private static final Path SOURCES = Path.of("src/main/java/cjherm/familytreeviewer");
    private static final List<String> LOWER = List.of("problem", "gedcom", "model", "chronicle");
    private static final List<String> FORBIDDEN = List.of(
            "import javafx.", "import cjherm.familytreeviewer.texts.", "import cjherm.familytreeviewer.ui.",
            "import cjherm.familytreeviewer.app.");

    @Test
    void lowerLayersUseNoUiSettingsOrTexts() throws IOException {
        List<String> violations = new ArrayList<>();
        for (String pkg : LOWER) {
            try (Stream<Path> files = Files.walk(SOURCES.resolve(pkg))) {
                for (Path file : files.filter(f -> f.toString().endsWith(".java")).toList()) {
                    for (String line : Files.readAllLines(file)) {
                        if (FORBIDDEN.stream().anyMatch(line::startsWith)) {
                            violations.add(SOURCES.relativize(file) + ": " + line);
                        }
                    }
                }
            }
        }
        assertEquals(List.of(), violations);
    }

    /**
     * Network, updates and map report problems as {@code ProblemException}s too, so their messages carry no
     * translated text and no personal data (e.g. a place name in a search address).
     */
    @Test
    void serviceLayersUseNoUiOrTexts() throws IOException {
        List<String> forbidden = List.of(
                "import javafx.", "import cjherm.familytreeviewer.texts.", "import cjherm.familytreeviewer.ui.");
        List<String> violations = new ArrayList<>();
        for (String pkg : List.of("net", "update", "map")) {
            try (Stream<Path> files = Files.walk(SOURCES.resolve(pkg))) {
                for (Path file : files.filter(f -> f.toString().endsWith(".java")).toList()) {
                    for (String line : Files.readAllLines(file)) {
                        if (forbidden.stream().anyMatch(line::startsWith)) {
                            violations.add(SOURCES.relativize(file) + ": " + line);
                        }
                    }
                }
            }
        }
        assertEquals(List.of(), violations);
    }

    @Test
    void onlyMainWindowAndSettingsDialogReadTheSettings() throws IOException {
        Path ui = SOURCES.resolve("ui");
        List<String> violations = new ArrayList<>();
        try (Stream<Path> files = Files.walk(ui)) {
            for (Path file : files.filter(f -> f.toString().endsWith(".java")).toList()) {
                String pkg = ui.relativize(file).getName(0).toString();
                if (pkg.equals("main") || pkg.equals("settings")) {
                    continue;
                }
                if (Files.readAllLines(file).contains("import cjherm.familytreeviewer.app.AppSettings;")) {
                    violations.add(SOURCES.relativize(file).toString());
                }
            }
        }
        assertEquals(List.of(), violations);
    }

    /**
     * JavaFX's own Cancel button has no translation for every language (e.g. Polish), so dialogs use
     * {@code Dialogs.cancelButton()}, whose text comes from the language files.
     */
    @Test
    void dialogsUseTheTranslatedCancelButton() throws IOException {
        List<String> violations = new ArrayList<>();
        try (Stream<Path> files = Files.walk(SOURCES)) {
            for (Path file : files.filter(f -> f.toString().endsWith(".java")).toList()) {
                if (!file.endsWith(Path.of("ui", "common", "Dialogs.java"))
                        && Files.readString(file).contains("ButtonType.CANCEL")) {
                    violations.add(SOURCES.relativize(file).toString());
                }
            }
        }
        assertEquals(List.of(), violations);
    }
}
