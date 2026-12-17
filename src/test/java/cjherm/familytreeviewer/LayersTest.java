package cjherm.familytreeviewer;

import org.junit.jupiter.api.Test;

import java.io.File;
import java.io.IOException;
import java.nio.file.Files;
import java.nio.file.Path;
import java.util.ArrayDeque;
import java.util.ArrayList;
import java.util.Deque;
import java.util.HashSet;
import java.util.List;
import java.util.Map;
import java.util.Set;
import java.util.TreeMap;
import java.util.TreeSet;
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
     * Network, updates, map and the Windows integration report problems as {@code ProblemException}s too, so their messages carry no
     * translated text and no personal data (e.g. a place name in a search address).
     */
    @Test
    void serviceLayersUseNoUiOrTexts() throws IOException {
        List<String> forbidden = List.of(
                "import javafx.", "import cjherm.familytreeviewer.texts.", "import cjherm.familytreeviewer.ui.");
        List<String> violations = new ArrayList<>();
        for (String pkg : List.of("net", "update", "map", "windows")) {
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

    /**
     * No two packages depend on each other, directly or through others: each package can be understood (and
     * changed) by looking only at the packages below it. The app package is the top: nothing uses it.
     */
    @Test
    void packagesHaveNoCycles() throws IOException {
        Map<String, Set<String>> uses = new TreeMap<>();
        try (Stream<Path> files = Files.walk(SOURCES)) {
            for (Path file : files.filter(f -> f.toString().endsWith(".java")).toList()) {
                String pkg = SOURCES.relativize(file.getParent()).toString().replace(File.separatorChar, '.');
                Set<String> targets = uses.computeIfAbsent(pkg, p -> new TreeSet<>());
                for (String line : Files.readAllLines(file)) {
                    if (line.startsWith("import cjherm.familytreeviewer.")) {
                        String imported = line.substring("import cjherm.familytreeviewer.".length(), line.length() - 1);
                        String target = imported.substring(0, imported.lastIndexOf('.'));
                        if (!target.equals(pkg)) {
                            targets.add(target);
                        }
                    }
                }
            }
        }
        List<String> cycles = new ArrayList<>();
        Set<String> reported = new HashSet<>();
        for (String pkg : uses.keySet()) {
            if (reported.contains(pkg)) {
                continue;
            }
            Set<String> cycle = new TreeSet<>();
            for (String other : reachable(uses, pkg)) {
                if (!other.equals(pkg) && reachable(uses, other).contains(pkg)) {
                    cycle.add(other);
                }
            }
            if (!cycle.isEmpty()) {
                cycle.add(pkg);
                reported.addAll(cycle);
                cycles.add(String.join(" <-> ", cycle));
            }
        }
        assertEquals(List.of(), cycles);
    }

    private static Set<String> reachable(Map<String, Set<String>> uses, String start) {
        Set<String> seen = new HashSet<>();
        Deque<String> todo = new ArrayDeque<>(List.of(start));
        while (!todo.isEmpty()) {
            for (String next : uses.getOrDefault(todo.pop(), Set.of())) {
                if (seen.add(next)) {
                    todo.push(next);
                }
            }
        }
        return seen;
    }

    @Test
    void onlyMainWindowAndSettingsDialogReadTheSettings() throws IOException {
        Path ui = SOURCES.resolve("ui");
        List<String> violations = new ArrayList<>();
        try (Stream<Path> files = Files.walk(ui)) {
            for (Path file : files.filter(f -> f.toString().endsWith(".java")).toList()) {
                String pkg = ui.relativize(file).getName(0).toString();
                // the file dialogs remember the folder used last, wherever they are opened
                if (pkg.equals("main") || pkg.equals("settings") || file.endsWith("ChronicleFileChooser.java")) {
                    continue;
                }
                if (Files.readAllLines(file).contains("import cjherm.familytreeviewer.config.AppSettings;")) {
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
