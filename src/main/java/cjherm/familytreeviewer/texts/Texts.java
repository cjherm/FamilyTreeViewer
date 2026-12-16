package cjherm.familytreeviewer.texts;

import org.w3c.dom.Document;
import org.w3c.dom.Element;
import org.w3c.dom.NodeList;

import javax.xml.XMLConstants;
import javax.xml.parsers.DocumentBuilderFactory;
import java.io.BufferedReader;
import java.io.IOException;
import java.io.InputStream;
import java.io.InputStreamReader;
import java.nio.charset.StandardCharsets;
import java.nio.file.Files;
import java.nio.file.Path;
import java.nio.file.StandardCopyOption;
import java.util.ArrayList;
import java.util.Collections;
import java.util.Comparator;
import java.util.HashSet;
import java.util.LinkedHashMap;
import java.util.List;
import java.util.Locale;
import java.util.Map;
import java.util.Set;
import java.util.regex.Matcher;
import java.util.regex.Pattern;
import java.util.stream.Stream;

/**
 * All user-visible texts of the application, loaded from an XML file in this package
 * (e.g. {@code default.xml}):
 *
 * <pre>{@code
 * <texts language="en" name="English" locale="en-GB">
 *   <text key="common.cancel">Cancel</text>
 *   <text key="anniversary.birth">{0} (turns {1})</text>
 * </texts>
 * }</pre>
 * Placeholders {@code {0}}, {@code {1}}, … are replaced by the arguments of
 * {@link #get(String, Object...)}; {@code \n} in a text is a line break. Texts missing in the
 * chosen language fall back to English ({@code default.xml}); unknown keys show the key itself,
 * so a gap is visible but never crashes the program.
 * <p>
 * Built-in languages are listed in {@code languages.txt} (one file name per line). The user can
 * add own language files ({@link #importLanguage}); they are copied to
 * {@code %LOCALAPPDATA%\FamilyTreeViewer\languages}. Texts of other languages that do not fit
 * the program (placeholders the English text does not have, lists with the wrong number of
 * entries) are dropped when loading and shown in English; keys the program does not know are
 * ignored.
 */
public final class Texts {

    /** File of the default language (English) and fallback for missing texts; every key must exist in it. */
    public static final String DEFAULT_FILE = "default.xml";

    /** Prefix of the IDs of languages added by the user (followed by the file name). */
    private static final String IMPORTED_PREFIX = "user:";

    /** System property with a language used until {@link #use} is called (set by the tests). */
    private static final String LANGUAGE_PROPERTY = "familytreeviewer.language";

    /** System property with the folder of added languages (set by the tests). */
    private static final String DIRECTORY_PROPERTY = "familytreeviewer.languages";

    /** Index of the built-in language files. */
    private static final String LANGUAGES_FILE = "languages.txt";

    /** Larger files are certainly no language files. */
    private static final long MAX_FILE_SIZE = 5L * 1024 * 1024;

    /** Comma lists the program splits into a fixed number of entries. */
    private static final Map<String, Integer> LIST_SIZES = Map.of("date.months", 12, "calendar.weekdays", 7);

    private static final Pattern PLACEHOLDER = Pattern.compile("\\{(\\d+)}");

    /**
     * A selectable language.
     *
     * @param id     file name of a built-in language, or {@code user:<file name>} for an added one
     * @param name   name of the language in that language, e.g. "Deutsch"
     * @param locale locale for number formats and the standard dialog buttons
     * @param path   file of an added language, {@code null} for built-in ones
     */
    public record Language(String id, String name, Locale locale, Path path) {

        /** Whether the user added this language (it can be removed again). */
        public boolean isImported() {
            return path != null;
        }

        @Override
        public String toString() {
            return isImported() ? Texts.get("language.imported", name, path.getFileName()) : name;
        }
    }

    /**
     * Result of checking a language file before adding it.
     *
     * @param name    name of the language (from the file, else the file name)
     * @param total   number of texts the program uses
     * @param missing keys that are missing or unusable and will be shown in English
     */
    public record Check(String name, int total, List<String> missing) {
    }

    private static Map<String, String> fallback;
    private static Map<String, String> texts;
    private static Language language;

    private Texts() {
    }

    /**
     * Switches to the language with the ID {@code id}; call before building the UI.
     * An unknown or unreadable language uses the default language.
     */
    public static synchronized void use(String id) {
        Language chosen = languages().stream().filter(l -> l.id().equals(id)).findFirst()
                .orElse(defaultLanguage());
        try {
            texts = DEFAULT_FILE.equals(chosen.id()) ? defaults() : usable(read(chosen));
            language = chosen;
        } catch (Exception e) {
            texts = defaults();
            language = defaultLanguage();
        }
    }

    /** The language in use. */
    public static synchronized Language language() {
        current();
        return language;
    }

    /** Locale of the language in use, for number and date formats and the standard dialog buttons. */
    public static Locale locale() {
        return language().locale();
    }

    /** The built-in languages (the default language first), then the ones added by the user. */
    public static List<Language> languages() {
        List<Language> result = new ArrayList<>();
        result.add(defaultLanguage());
        try (InputStream in = Texts.class.getResourceAsStream(LANGUAGES_FILE)) {
            if (in != null) {
                BufferedReader reader = new BufferedReader(new InputStreamReader(in, StandardCharsets.UTF_8));
                for (String line; (line = reader.readLine()) != null; ) {
                    String file = line.strip();
                    if (!file.isEmpty() && !file.startsWith("#") && !file.equals(DEFAULT_FILE)
                            && Texts.class.getResource(file) != null) {
                        result.add(describe(file, null));
                    }
                }
            }
        } catch (Exception e) {
            // keep the languages found so far
        }
        result.addAll(importedLanguages());
        return result;
    }

    /** Folder of the languages added by the user. */
    public static Path directory() {
        String configured = System.getProperty(DIRECTORY_PROPERTY);
        if (configured != null && !configured.isBlank()) {
            return Path.of(configured);
        }
        String localAppData = System.getenv("LOCALAPPDATA");
        Path base = localAppData != null && !localAppData.isBlank()
                ? Path.of(localAppData) : Path.of(System.getProperty("user.home"), "AppData", "Local");
        return base.resolve("FamilyTreeViewer").resolve("languages");
    }

    /**
     * Checks whether {@code file} can be used as a language.
     *
     * @throws IOException with a message for the user if it is no language file for this program
     */
    public static Check inspect(Path file) throws IOException {
        String fileName = file.getFileName().toString();
        if (Files.size(file) > MAX_FILE_SIZE) {
            throw new IOException(get("language.tooLarge", fileName));
        }
        Element root;
        try (InputStream in = Files.newInputStream(file)) {
            root = parse(in).getDocumentElement();
        } catch (IOException e) {
            throw e;
        } catch (Exception e) {
            throw new IOException(get("language.notLanguageFile", fileName), e);
        }
        if (!"texts".equals(root.getTagName())) {
            throw new IOException(get("language.notLanguageFile", fileName));
        }
        Map<String, String> usable = usable(texts(root));
        if (usable.keySet().stream().noneMatch(defaults()::containsKey)) {
            throw new IOException(get("language.noKnownTexts", fileName));
        }
        List<String> missing = defaults().keySet().stream().filter(k -> !usable.containsKey(k)).toList();
        String name = root.getAttribute("name").strip();
        return new Check(name.isEmpty() ? withoutExtension(fileName) : name, defaults().size(), missing);
    }

    /** Whether an added language with the same file name as {@code file} exists already. */
    public static boolean isImported(Path file) {
        return Files.exists(directory().resolve(file.getFileName().toString()));
    }

    /** Copies {@code file} into {@link #directory()} (replacing one with the same name) and returns its language. */
    public static Language importLanguage(Path file) throws IOException {
        Path target = directory().resolve(file.getFileName().toString());
        Files.createDirectories(target.getParent());
        Files.copy(file, target, StandardCopyOption.REPLACE_EXISTING);
        return describe(IMPORTED_PREFIX + target.getFileName(), target);
    }

    /** Deletes an added language. */
    public static void removeLanguage(Language language) throws IOException {
        if (language.isImported()) {
            Files.deleteIfExists(language.path());
        }
    }

    /** The text for {@code key} with the placeholders replaced by {@code args}. */
    public static String get(String key, Object... args) {
        String text = current().get(key);
        if (text == null) {
            text = defaults().get(key);
        }
        if (text == null) {
            return key;
        }
        for (int i = 0; i < args.length; i++) {
            text = text.replace("{" + i + "}", String.valueOf(args[i]));
        }
        return text;
    }

    /**
     * Text for a count: {@code key.one} for 1, otherwise {@code key.other};
     * {@code {0}} is the count, further arguments follow as {@code {1}}, ….
     * A language may add {@code key.few} for numbers ending in 2–4 (but not 12–14), as Polish
     * needs it ("2 osoby", but "5 osób"); without it {@code key.other} is used.
     */
    public static String count(String key, long n, Object... args) {
        Object[] all = new Object[args.length + 1];
        all[0] = n;
        System.arraycopy(args, 0, all, 1, args.length);
        long lastDigit = Math.abs(n) % 10;
        long lastTwo = Math.abs(n) % 100;
        boolean few = lastDigit >= 2 && lastDigit <= 4 && (lastTwo < 12 || lastTwo > 14);
        if (n != 1 && few && current().containsKey(key + ".few")) {
            return get(key + ".few", all);
        }
        return get(key + (n == 1 ? ".one" : ".other"), all);
    }

    /** All texts of a built-in language file in file order, unchecked (for tests). */
    public static Map<String, String> load(String file) {
        try (InputStream in = Texts.class.getResourceAsStream(file)) {
            if (in == null) {
                throw new IllegalArgumentException("Text file not found: " + file);
            }
            return texts(parse(in).getDocumentElement());
        } catch (IllegalArgumentException e) {
            throw e;
        } catch (Exception e) {
            throw new IllegalStateException("Text file " + file + " cannot be read", e);
        }
    }

    /** Attribute {@code attribute} of the root element of a built-in language file, e.g. {@code name}. */
    public static String attribute(String file, String attribute) {
        try (InputStream in = Texts.class.getResourceAsStream(file)) {
            return in == null ? "" : parse(in).getDocumentElement().getAttribute(attribute);
        } catch (Exception e) {
            return "";
        }
    }

    /**
     * The texts of another language that fit the program: a text is dropped (and shown in
     * English) if it uses a placeholder the English text does not have, or if it is a list with
     * the wrong number of entries. Keys the program does not know are kept; they are never asked for.
     */
    static Map<String, String> usable(Map<String, String> raw) {
        Map<String, String> result = new LinkedHashMap<>();
        raw.forEach((key, text) -> {
            String reference = defaults().get(key.endsWith(".few") ? key.replaceFirst("\\.few$", ".other") : key);
            boolean fits = reference == null
                    || (placeholders(reference).containsAll(placeholders(text)) && listFits(key, text));
            if (fits && !text.isBlank()) {
                result.put(key, text);
            }
        });
        return Collections.unmodifiableMap(result);
    }

    private static boolean listFits(String key, String text) {
        Integer size = LIST_SIZES.get(key);
        return size == null || text.split(",", -1).length == size;
    }

    private static Set<String> placeholders(String text) {
        Set<String> result = new HashSet<>();
        Matcher m = PLACEHOLDER.matcher(text);
        while (m.find()) {
            result.add(m.group(1));
        }
        return result;
    }

    private static List<Language> importedLanguages() {
        Path dir = directory();
        if (!Files.isDirectory(dir)) {
            return List.of();
        }
        List<Language> result = new ArrayList<>();
        try (Stream<Path> files = Files.list(dir)) {
            for (Path file : files.filter(f -> f.getFileName().toString().toLowerCase(Locale.ROOT).endsWith(".xml"))
                    .sorted(Comparator.comparing(f -> f.getFileName().toString().toLowerCase(Locale.ROOT)))
                    .toList()) {
                try {
                    result.add(describe(IMPORTED_PREFIX + file.getFileName(), file));
                } catch (Exception e) {
                    // unreadable file: not offered
                }
            }
        } catch (IOException e) {
            // no added languages
        }
        return result;
    }

    private static Language defaultLanguage() {
        return describe(DEFAULT_FILE, null);
    }

    private static Language describe(String id, Path path) {
        Element root;
        try (InputStream in = open(id, path)) {
            root = parse(in).getDocumentElement();
        } catch (Exception e) {
            if (path != null) {
                throw new IllegalStateException("Language file " + path + " cannot be read", e);
            }
            return new Language(id, id, Locale.UK, null);
        }
        String name = root.getAttribute("name").strip();
        String fileName = path != null ? path.getFileName().toString() : id;
        return new Language(id, name.isEmpty() ? withoutExtension(fileName) : name, locale(root), path);
    }

    private static Locale locale(Element root) {
        for (String attribute : List.of("locale", "language")) {
            String tag = root.getAttribute(attribute).strip();
            Locale locale = tag.isEmpty() ? null : Locale.forLanguageTag(tag);
            if (locale != null && !locale.getLanguage().isEmpty()) {
                return locale;
            }
        }
        return Locale.UK;
    }

    private static Map<String, String> read(Language language) throws Exception {
        try (InputStream in = open(language.id(), language.path())) {
            return texts(parse(in).getDocumentElement());
        }
    }

    private static InputStream open(String id, Path path) throws IOException {
        if (path != null) {
            return Files.newInputStream(path);
        }
        InputStream in = Texts.class.getResourceAsStream(id);
        if (in == null) {
            throw new IOException("Text file not found: " + id);
        }
        return in;
    }

    private static Map<String, String> texts(Element root) {
        Map<String, String> result = new LinkedHashMap<>();
        NodeList list = root.getElementsByTagName("text");
        for (int i = 0; i < list.getLength(); i++) {
            Element element = (Element) list.item(i);
            String key = element.getAttribute("key").strip();
            if (!key.isEmpty()) {
                result.put(key, element.getTextContent().replace("\\n", "\n"));
            }
        }
        return Collections.unmodifiableMap(result);
    }

    private static String withoutExtension(String fileName) {
        int dot = fileName.lastIndexOf('.');
        return dot > 0 ? fileName.substring(0, dot) : fileName;
    }

    private static synchronized Map<String, String> current() {
        if (texts == null) {
            use(System.getProperty(LANGUAGE_PROPERTY, DEFAULT_FILE));
        }
        return texts;
    }

    private static synchronized Map<String, String> defaults() {
        if (fallback == null) {
            fallback = load(DEFAULT_FILE);
        }
        return fallback;
    }

    /** Parser without DTDs and external entities. */
    private static Document parse(InputStream in) throws Exception {
        DocumentBuilderFactory factory = DocumentBuilderFactory.newInstance();
        factory.setFeature("http://apache.org/xml/features/disallow-doctype-decl", true);
        factory.setAttribute(XMLConstants.ACCESS_EXTERNAL_DTD, "");
        factory.setAttribute(XMLConstants.ACCESS_EXTERNAL_SCHEMA, "");
        factory.setExpandEntityReferences(false);
        return factory.newDocumentBuilder().parse(in);
    }
}
