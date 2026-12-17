package cjherm.familytreeviewer.texts;

import org.w3c.dom.Document;
import org.w3c.dom.Element;
import org.w3c.dom.NodeList;

import javax.xml.XMLConstants;
import javax.xml.parsers.DocumentBuilderFactory;
import java.io.IOException;
import java.io.InputStream;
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
import java.util.function.Supplier;
import java.util.regex.Matcher;
import java.util.regex.Pattern;
import java.util.stream.Stream;

/**
 * Finding, reading and checking language files: the shipped ones in the {@code texts} folder next to the exe,
 * the ones added by the user, and {@code default.xml} inside the program. Files changed by hand must never
 * crash the program: whatever does not fit is rejected or left out here. {@link Texts} looks the texts up.
 */
final class LanguageFiles {

    /** Prefix of the IDs of languages added by the user (followed by the file name). */
    static final String IMPORTED_PREFIX = "user:";

    /** System property with the folder of added languages (set by the tests). */
    private static final String DIRECTORY_PROPERTY = "familytreeviewer.languages";

    /**
     * System property with the folder of the languages shipped with the program (set for
     * {@code gradle run} and the tests); without it the folder {@code texts} next to the exe is used.
     */
    private static final String TEXTS_PROPERTY = "familytreeviewer.texts";

    /** Folder of the shipped languages next to the exe. */
    private static final String TEXTS_FOLDER = "texts";

    /** Larger files are certainly no language files. */
    private static final long MAX_FILE_SIZE = 5L * 1024 * 1024;

    /** Comma lists the program splits into a fixed number of entries. */
    private static final Map<String, Integer> LIST_SIZES = Map.of("date.months", 12, "date.monthsAfterDay", 12, "calendar.weekdays", 7);

    private static final Pattern PLACEHOLDER = Pattern.compile("\\{(\\d+)}");

    /** The English texts every key must exist in. */
    private final Supplier<Map<String, String>> defaults;

    LanguageFiles(Supplier<Map<String, String>> defaults) {
        this.defaults = defaults;
    }

    /** English first, then the languages shipped in the {@code texts} folder, then the ones added by the user. */
    List<Texts.Language> languages() {
        List<Texts.Language> result = new ArrayList<>();
        result.add(defaultLanguage());
        Path shipped = textsDirectory();
        if (shipped != null) {
            result.addAll(languagesIn(shipped, ""));
        }
        result.addAll(languagesIn(directory(), IMPORTED_PREFIX));
        return result;
    }

    /** Folder of the languages shipped with the program, or {@code null} if it is unknown. */
    static Path textsDirectory() {
        String configured = System.getProperty(TEXTS_PROPERTY);
        if (configured != null && !configured.isBlank()) {
            return Path.of(configured);
        }
        String exe = System.getProperty("jpackage.app-path");
        if (exe != null && !exe.isBlank()) {
            Path parent = Path.of(exe).toAbsolutePath().getParent();
            return parent == null ? null : parent.resolve(TEXTS_FOLDER);
        }
        return null;
    }

    /** Folder of the languages added by the user. */
    static Path directory() {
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
    Texts.Check inspect(Path file) throws IOException {
        String fileName = file.getFileName().toString();
        long size;
        try {
            size = Files.size(file);
        } catch (IOException | RuntimeException e) {
            throw new LanguageFileException(Texts.get("language.unreadable", fileName), e);
        }
        if (size > MAX_FILE_SIZE) {
            throw new LanguageFileException(Texts.get("language.tooLarge", fileName));
        }
        Element root;
        try (InputStream in = Files.newInputStream(file)) {
            root = parse(in).getDocumentElement();
        } catch (IOException e) {
            throw new LanguageFileException(Texts.get("language.unreadable", fileName), e);
        } catch (Exception e) {
            throw new LanguageFileException(Texts.get("language.notLanguageFile", fileName), e);
        }
        if (!"texts".equals(root.getTagName())) {
            throw new LanguageFileException(Texts.get("language.notLanguageFile", fileName));
        }
        Map<String, String> usable = usable(texts(root));
        Map<String, String> english = defaults.get();
        if (usable.keySet().stream().noneMatch(english::containsKey)) {
            throw new LanguageFileException(Texts.get("language.noKnownTexts", fileName));
        }
        List<String> missing = english.keySet().stream().filter(k -> !usable.containsKey(k)).toList();
        String name = root.getAttribute("name").strip();
        return new Texts.Check(name.isEmpty() ? withoutExtension(fileName) : name, english.size(), missing);
    }

    /**
     * Messages for the language files in the {@code texts} folder and among the added languages
     * that do not fit this program version: rejected files (not offered) and incomplete ones
     * (offered, missing texts appear in English). Reads the folders anew, so files deleted, copied
     * or changed while the program runs are taken into account.
     */
    List<String> problems() {
        List<String> result = new ArrayList<>();
        for (Path file : languageFiles()) {
            try {
                Texts.Check check = inspect(file);
                if (!check.missing().isEmpty()) {
                    result.add(Texts.get("language.incompleteLine", file.getFileName(), check.missing().size(),
                            check.total()));
                }
            } catch (IOException e) {
                result.add(e.getMessage());
            }
        }
        return result;
    }

    /** Whether an added language with the same file name as {@code file} exists already. */
    static boolean isImported(Path file) {
        return Files.exists(directory().resolve(file.getFileName().toString()));
    }

    /** Copies {@code file} into {@link #directory()} (replacing one with the same name) and returns its language. */
    static Texts.Language importLanguage(Path file) throws IOException {
        Path target = directory().resolve(file.getFileName().toString());
        Files.createDirectories(target.getParent());
        Files.copy(file, target, StandardCopyOption.REPLACE_EXISTING);
        return describe(IMPORTED_PREFIX + target.getFileName(), target);
    }

    /** Deletes an added language. */
    static void removeLanguage(Texts.Language language) throws IOException {
        if (language.isImported()) {
            Files.deleteIfExists(language.path());
        }
    }

    /**
     * The texts of another language that fit the program: a text is dropped (and shown in
     * English) if it uses a placeholder the English text does not have, or if it is a list with
     * the wrong number of entries. Keys the program does not know are kept; they are never asked for.
     */
    Map<String, String> usable(Map<String, String> raw) {
        Map<String, String> english = defaults.get();
        Map<String, String> result = new LinkedHashMap<>();
        raw.forEach((key, text) -> {
            String reference = english.get(key.endsWith(".few") ? key.replaceFirst("\\.few$", ".other") : key);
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

    /** The readable language files in {@code dir} (sorted by file name), with IDs {@code prefix + file name}. */
    private List<Texts.Language> languagesIn(Path dir, String prefix) {
        List<Texts.Language> result = new ArrayList<>();
        for (Path file : xmlFiles(dir)) {
            try {
                inspect(file); // files that are no language file for this program are not offered
                result.add(describe(prefix + file.getFileName(), file));
            } catch (Exception e) {
                // rejected, deleted meanwhile or unreadable: not offered (see problems())
            }
        }
        return result;
    }

    /** The language files of the {@code texts} folder and the added languages. */
    private static List<Path> languageFiles() {
        List<Path> result = new ArrayList<>();
        Path shipped = textsDirectory();
        if (shipped != null) {
            result.addAll(xmlFiles(shipped));
        }
        result.addAll(xmlFiles(directory()));
        return result;
    }

    /** The {@code *.xml} files in {@code dir} except {@code default.xml}, sorted by name; empty if unreadable. */
    private static List<Path> xmlFiles(Path dir) {
        if (dir == null || !Files.isDirectory(dir)) {
            return List.of();
        }
        try (Stream<Path> files = Files.list(dir)) {
            return files.filter(f -> f.getFileName().toString().toLowerCase(Locale.ROOT).endsWith(".xml"))
                    .filter(f -> !f.getFileName().toString().equalsIgnoreCase(Texts.DEFAULT_FILE))
                    .filter(Files::isRegularFile)
                    .sorted(Comparator.comparing(f -> f.getFileName().toString().toLowerCase(Locale.ROOT)))
                    .toList();
        } catch (IOException | RuntimeException e) {
            return List.of();
        }
    }

    static Texts.Language defaultLanguage() {
        return describe(Texts.DEFAULT_FILE, null);
    }

    private static Texts.Language describe(String id, Path path) {
        Element root;
        try (InputStream in = open(id, path)) {
            root = parse(in).getDocumentElement();
        } catch (Exception e) {
            if (path != null) {
                throw new IllegalStateException("Language file " + path + " cannot be read", e);
            }
            return new Texts.Language(id, id, Locale.UK, null);
        }
        String name = root.getAttribute("name").strip();
        String fileName = path != null ? path.getFileName().toString() : id;
        return new Texts.Language(id, name.isEmpty() ? withoutExtension(fileName) : name, locale(root), path);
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

    /** All texts of a language in file order, unchecked. */
    static Map<String, String> read(Texts.Language language) throws Exception {
        try (InputStream in = open(language.id(), language.path())) {
            return texts(parse(in).getDocumentElement());
        }
    }

    /** All texts of a language file inside the program ({@code default.xml}) in file order, unchecked. */
    static Map<String, String> readResource(String file) {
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
    static String attribute(String file, String attribute) {
        try (InputStream in = Texts.class.getResourceAsStream(file)) {
            return in == null ? "" : parse(in).getDocumentElement().getAttribute(attribute);
        } catch (Exception e) {
            return "";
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
