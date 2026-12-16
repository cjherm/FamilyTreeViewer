package cjherm.familytreeviewer.texts;

import org.junit.jupiter.api.Test;

import java.io.IOException;
import java.nio.file.Files;
import java.nio.file.Path;
import java.util.ArrayList;
import java.util.HashSet;
import java.util.List;
import java.util.Locale;
import java.util.Map;
import java.util.Set;
import java.util.regex.Matcher;
import java.util.regex.Pattern;
import java.util.stream.Stream;

import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertFalse;
import static org.junit.jupiter.api.Assertions.assertTrue;

class TextsTest {

    /** String literals that look like a text key, e.g. "personView.edit" or the prefix "role." + …. */
    private static final Pattern KEY_LITERAL = Pattern.compile("\"([a-z][A-Za-z]*(?:\\.[A-Za-z0-9]+)*\\.?)\"");

    /** Literals with a dot that are file names, not keys. */
    private static final Pattern FILE_NAME = Pattern.compile(".*\\.(xml|ged|properties|lock|tmp|css|png|txt|ico|exe)");

    private static final Map<String, String> DEFAULTS = Texts.load(Texts.DEFAULT_FILE);

    @Test
    void replacesPlaceholdersAndLineBreaks() {
        // the tests run in German (system property in build.gradle.kts)
        assertEquals("„Karl“ bearbeiten", Texts.get("undo.editPerson", "Karl"));
        assertEquals("Die Datei existiert bereits:\nx.ged", Texts.get("error.exists", "x.ged"));
    }

    @Test
    void countsUseSingularAndPlural() {
        assertEquals("1 Person", Texts.count("count.persons", 1));
        assertEquals("3 Personen", Texts.count("count.persons", 3));
        assertEquals("0 Personen", Texts.count("count.persons", 0));
    }

    @Test
    void unknownKeyShowsTheKey() {
        assertEquals("no.such.key", Texts.get("no.such.key"));
    }

    @Test
    void defaultIsEnglish() {
        assertEquals("English", Texts.attribute(Texts.DEFAULT_FILE, "name"));
        assertEquals("en", Texts.attribute(Texts.DEFAULT_FILE, "language"));
        assertEquals("Cancel", DEFAULTS.get("common.cancel"));
    }

    @Test
    void defaultIsListedFirstAndGermanIsAvailable() {
        List<Texts.Language> languages = Texts.languages();
        assertEquals(Texts.DEFAULT_FILE, languages.get(0).file());
        assertEquals(Locale.UK, languages.get(0).locale());
        Texts.Language german = languages.stream().filter(l -> l.file().equals("german.xml")).findFirst().orElseThrow();
        assertEquals("Deutsch", german.name());
        assertEquals(Locale.GERMANY, german.locale());
    }

    @Test
    void polishCountsUseThreeForms() {
        Texts.Language before = Texts.language();
        try {
            Texts.use("polish.xml");
            assertEquals("1 osoba", Texts.count("count.persons", 1));
            assertEquals("3 osoby", Texts.count("count.persons", 3));
            assertEquals("5 osób", Texts.count("count.persons", 5));
            assertEquals("12 osób", Texts.count("count.persons", 12));
            assertEquals("22 osoby", Texts.count("count.persons", 22));
            assertEquals("Anuluj", Texts.get("common.cancel"));
        } finally {
            Texts.use(before.file());
        }
    }

    @Test
    void unknownLanguageFallsBackToDefault() {
        Texts.Language before = Texts.language();
        try {
            Texts.use("klingon.xml");
            assertEquals(Texts.DEFAULT_FILE, Texts.language().file());
            assertEquals("Cancel", Texts.get("common.cancel"));
        } finally {
            Texts.use(before.file());
        }
    }

    @Test
    void everyListedLanguageHasAllTexts() {
        for (Texts.Language language : Texts.languages()) {
            Map<String, String> texts = Texts.load(language.file());
            List<String> missing = DEFAULTS.keySet().stream().filter(k -> !texts.containsKey(k)).toList();
            assertTrue(missing.isEmpty(), language.file() + " lacks " + missing);
        }
    }

    @Test
    void textsHaveNoSurroundingWhitespace() {
        DEFAULTS.forEach((key, text) -> {
            assertFalse(text.isBlank(), key);
            assertEquals(text.strip(), text, key);
        });
    }

    @Test
    void everyKeyInTheCodeExists() throws IOException {
        List<String> missing = new ArrayList<>();
        Set<String> namespaces = new HashSet<>();
        DEFAULTS.keySet().forEach(k -> namespaces.add(k.substring(0, k.indexOf('.'))));
        for (String literal : keyLiterals()) {
            String namespace = literal.contains(".") ? literal.substring(0, literal.indexOf('.')) : literal;
            if (!literal.contains(".") || !namespaces.contains(namespace) || FILE_NAME.matcher(literal).matches()) {
                continue;
            }
            boolean known = literal.endsWith(".")
                    ? DEFAULTS.keySet().stream().anyMatch(k -> k.startsWith(literal))
                    : DEFAULTS.containsKey(literal) || DEFAULTS.containsKey(literal + ".one");
            if (!known) {
                missing.add(literal);
            }
        }
        assertTrue(missing.isEmpty(), "Keys missing in german.xml: " + missing);
    }

    @Test
    void everyTextIsUsed() throws IOException {
        Set<String> literals = keyLiterals();
        List<String> unused = new ArrayList<>();
        for (String key : DEFAULTS.keySet()) {
            String base = key.replaceFirst("\\.(one|few|other)$", "");
            boolean used = literals.contains(key) || literals.contains(base)
                    || literals.stream().anyMatch(l -> l.endsWith(".") && key.startsWith(l));
            if (!used) {
                unused.add(key);
            }
        }
        assertTrue(unused.isEmpty(), "Texts not used in the code: " + unused);
    }

    @Test
    void countsHaveBothForms() {
        for (String key : DEFAULTS.keySet()) {
            if (key.endsWith(".one")) {
                assertTrue(DEFAULTS.containsKey(key.replaceFirst("\\.one$", ".other")), key);
            }
        }
    }

    private static Set<String> keyLiterals() throws IOException {
        Set<String> result = new HashSet<>();
        try (Stream<Path> files = Files.walk(Path.of("src/main/java"))) {
            for (Path file : files.filter(f -> f.toString().endsWith(".java")).toList()) {
                Matcher m = KEY_LITERAL.matcher(Files.readString(file));
                while (m.find()) {
                    result.add(m.group(1));
                }
            }
        }
        return result;
    }
}
