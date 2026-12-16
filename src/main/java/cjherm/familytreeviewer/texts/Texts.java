package cjherm.familytreeviewer.texts;

import org.w3c.dom.Document;
import org.w3c.dom.Element;
import org.w3c.dom.NodeList;

import javax.xml.XMLConstants;
import javax.xml.parsers.DocumentBuilderFactory;
import java.io.BufferedReader;
import java.io.InputStream;
import java.io.InputStreamReader;
import java.nio.charset.StandardCharsets;
import java.util.ArrayList;
import java.util.Collections;
import java.util.LinkedHashMap;
import java.util.List;
import java.util.Locale;
import java.util.Map;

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
 * chosen language fall back to English ({@code default.xml}); unknown keys show the key itself, so a gap is visible
 * but never crashes the program.
 * <p>
 * Available languages are listed in {@code languages.txt} (one file name per line); adding a
 * language means adding its file and one line there.
 */
public final class Texts {

    /** File of the default language (English) and fallback for missing texts; every key must exist in it. */
    public static final String DEFAULT_FILE = "default.xml";

    /** System property with a language file used until {@link #use} is called (set by the tests). */
    private static final String LANGUAGE_PROPERTY = "familytreeviewer.language";

    /** Index of the available language files. */
    private static final String LANGUAGES_FILE = "languages.txt";

    /** A selectable language: its file, its name in that language and its locale. */
    public record Language(String file, String name, Locale locale) {
        @Override
        public String toString() {
            return name;
        }
    }

    private static Map<String, String> fallback;
    private static Map<String, String> texts;
    private static Language language;

    private Texts() {
    }

    /**
     * Switches to the language in {@code file} (a file in this package); call before building the UI.
     * An unknown or unreadable file uses the default language.
     */
    public static synchronized void use(String file) {
        Language chosen = languages().stream().filter(l -> l.file().equals(file)).findFirst()
                .orElse(defaultLanguage());
        try {
            texts = DEFAULT_FILE.equals(chosen.file()) ? defaults() : load(chosen.file());
            language = chosen;
        } catch (RuntimeException e) {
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

    /** All languages listed in {@code languages.txt} whose file exists, the default language first. */
    public static List<Language> languages() {
        List<Language> result = new ArrayList<>();
        result.add(defaultLanguage());
        try (InputStream in = Texts.class.getResourceAsStream(LANGUAGES_FILE)) {
            if (in == null) {
                return result;
            }
            BufferedReader reader = new BufferedReader(new InputStreamReader(in, StandardCharsets.UTF_8));
            for (String line; (line = reader.readLine()) != null; ) {
                String file = line.strip();
                if (file.isEmpty() || file.startsWith("#") || file.equals(DEFAULT_FILE)
                        || Texts.class.getResource(file) == null) {
                    continue;
                }
                result.add(describe(file));
            }
        } catch (Exception e) {
            // keep the languages found so far
        }
        return result;
    }

    private static Language defaultLanguage() {
        return describe(DEFAULT_FILE);
    }

    private static Language describe(String file) {
        String name = attribute(file, "name");
        String locale = attribute(file, "locale");
        return new Language(file, name.isEmpty() ? file : name,
                locale.isEmpty() ? Locale.UK : Locale.forLanguageTag(locale));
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

    /** All texts of a language file in file order (for tests and the language list). */
    public static Map<String, String> load(String file) {
        try (InputStream in = Texts.class.getResourceAsStream(file)) {
            if (in == null) {
                throw new IllegalArgumentException("Text file not found: " + file);
            }
            Element root = parse(in).getDocumentElement();
            Map<String, String> result = new LinkedHashMap<>();
            NodeList list = root.getElementsByTagName("text");
            for (int i = 0; i < list.getLength(); i++) {
                Element element = (Element) list.item(i);
                result.put(element.getAttribute("key"), element.getTextContent().replace("\\n", "\n"));
            }
            return Collections.unmodifiableMap(result);
        } catch (IllegalArgumentException e) {
            throw e;
        } catch (Exception e) {
            throw new IllegalStateException("Text file " + file + " cannot be read", e);
        }
    }

    /** Attribute {@code attribute} of the root element of a language file, e.g. {@code name}. */
    public static String attribute(String file, String attribute) {
        try (InputStream in = Texts.class.getResourceAsStream(file)) {
            return in == null ? "" : parse(in).getDocumentElement().getAttribute(attribute);
        } catch (Exception e) {
            return "";
        }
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
