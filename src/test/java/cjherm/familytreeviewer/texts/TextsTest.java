package cjherm.familytreeviewer.texts;

import org.junit.jupiter.api.Test;
import org.junit.jupiter.api.io.TempDir;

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
import static org.junit.jupiter.api.Assertions.assertThrows;
import static org.junit.jupiter.api.Assertions.assertTrue;

class TextsTest {

    /** String literals that look like a text key, e.g. "personView.edit" or the prefix "role." + …. */
    private static final Pattern KEY_LITERAL = Pattern.compile("\"([a-z][A-Za-z]*(?:\\.[A-Za-z0-9]+)*\\.?)\"");

    /** Literals with a dot that are file names, not keys. */
    private static final Pattern FILE_NAME = Pattern.compile(".*\\.(xml|ged|properties|lock|tmp|css|png|txt|ico|exe|ps1|zip|sha256)");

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
        assertEquals(Texts.DEFAULT_FILE, languages.get(0).id());
        assertEquals(Locale.UK, languages.get(0).locale());
        Texts.Language german = languages.stream().filter(l -> l.id().equals("german.xml")).findFirst().orElseThrow();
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
            Texts.use(before.id());
        }
    }

    @Test
    void unknownLanguageFallsBackToDefault() {
        Texts.Language before = Texts.language();
        try {
            Texts.use("klingon.xml");
            assertEquals(Texts.DEFAULT_FILE, Texts.language().id());
            assertEquals("Cancel", Texts.get("common.cancel"));
        } finally {
            Texts.use(before.id());
        }
    }

    @Test
    void everyListedLanguageHasAllTexts() {
        for (Texts.Language language : Texts.languages()) {
            if (language.isImported()) {
                continue;
            }
            Map<String, String> texts = Texts.load(language);
            List<String> missing = DEFAULTS.keySet().stream().filter(k -> !texts.containsKey(k)).toList();
            assertTrue(missing.isEmpty(), language.id() + " lacks " + missing);
        }
    }

    @Test
    void rejectsFilesThatAreNoLanguageFile(@TempDir Path dir) throws IOException {
        assertThrows(IOException.class, () -> Texts.inspect(write(dir, "broken.xml", "not xml at all")));
        assertThrows(IOException.class, () -> Texts.inspect(write(dir, "other.xml",
                "<project><text key=\"common.cancel\">x</text></project>")));
        assertThrows(IOException.class, () -> Texts.inspect(write(dir, "unknown.xml",
                "<texts name=\"X\"><text key=\"no.such.key\">x</text></texts>")));
    }

    @Test
    void reportsMissingTextsAndIgnoresUnknownKeys(@TempDir Path dir) throws IOException {
        Texts.Check check = Texts.inspect(write(dir, "partial.xml", """
                <texts name="Klingonisch" locale="tlh">
                  <text key="common.cancel">Qapla</text>
                  <text key="future.feature">ignored</text>
                </texts>"""));
        assertEquals("Klingonisch", check.name());
        assertEquals(DEFAULTS.size(), check.total());
        assertEquals(DEFAULTS.size() - 1, check.missing().size());
        assertFalse(check.missing().contains("common.cancel"));
    }

    @Test
    void dropsTextsThatDoNotFitTheProgram() {
        Map<String, String> usable = Texts.usable(Map.of(
                "undo.editPerson", "Edit {0} and {7}",
                "date.months", "only,three,months",
                "common.cancel", "Abort",
                "future.feature", "kept"));
        assertFalse(usable.containsKey("undo.editPerson"));
        assertFalse(usable.containsKey("date.months"));
        assertEquals("Abort", usable.get("common.cancel"));
    }

    @Test
    void importedLanguageCanBeUsedAndRemoved(@TempDir Path dir) throws IOException {
        Texts.Language before = Texts.language();
        Path file = write(dir, "test-language.xml", """
                <texts name="Testisch" locale="de-AT">
                  <text key="common.cancel">Abbruch</text>
                </texts>""");
        Texts.Language added = Texts.importLanguage(file);
        try {
            assertTrue(Texts.isImported(file));
            assertTrue(Texts.languages().stream().anyMatch(l -> l.id().equals(added.id()) && l.isImported()));
            assertEquals("Testisch", added.name());
            Texts.use(added.id());
            assertEquals("Abbruch", Texts.get("common.cancel"));
            assertEquals("Close", Texts.get("common.close")); // missing → English
            assertEquals(Locale.forLanguageTag("de-AT"), Texts.locale());
        } finally {
            Texts.removeLanguage(added);
            Texts.use(before.id());
        }
        assertFalse(Texts.isImported(file));
        assertTrue(Texts.languages().stream().noneMatch(l -> l.id().equals(added.id())));
    }

    @Test
    void filesChangedByHandAreReportedAndBrokenOnesNotOffered() throws IOException {
        Path dir = Files.createDirectories(Texts.directory());
        Path broken = write(dir, "zz-broken.xml", "<texts><text key=\"common.cancel\">x</texts>");
        Path partial = write(dir, "zz-partial.xml", "<texts name=\"Teil\"><text key=\"common.cancel\">x</text></texts>");
        try {
            List<String> problems = Texts.problems();
            assertTrue(problems.stream().anyMatch(p -> p.contains("zz-broken.xml")), problems.toString());
            assertTrue(problems.stream().anyMatch(p -> p.contains("zz-partial.xml")), problems.toString());
            List<String> offered = Texts.languages().stream().map(Texts.Language::id).toList();
            assertFalse(offered.contains("user:zz-broken.xml"));
            assertTrue(offered.contains("user:zz-partial.xml"));
        } finally {
            Files.deleteIfExists(broken);
            Files.deleteIfExists(partial);
        }
    }

    @Test
    void deletedLanguageFileDoesNotCrash() throws IOException {
        Texts.Language before = Texts.language();
        Path file = write(Files.createDirectories(Texts.directory()), "zz-gone.xml",
                "<texts name=\"Weg\"><text key=\"common.cancel\">x</text></texts>");
        Texts.Language gone = Texts.languages().stream().filter(l -> l.id().equals("user:zz-gone.xml"))
                .findFirst().orElseThrow();
        Files.delete(file);
        try {
            assertThrows(IOException.class, () -> Texts.inspect(file));
            assertTrue(Texts.problems().stream().noneMatch(p -> p.contains("zz-gone.xml")));
            Texts.use(gone.id());
            assertEquals(Texts.DEFAULT_FILE, Texts.language().id());
            assertEquals("Cancel", Texts.get("common.cancel"));
            Texts.removeLanguage(gone); // already gone: no error
        } finally {
            Texts.use(before.id());
        }
    }

    private static Path write(Path dir, String name, String content) throws IOException {
        return Files.writeString(dir.resolve(name), content);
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
