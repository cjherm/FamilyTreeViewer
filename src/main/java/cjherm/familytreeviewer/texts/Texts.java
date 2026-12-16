package cjherm.familytreeviewer.texts;

import org.w3c.dom.Document;
import org.w3c.dom.Element;
import org.w3c.dom.NodeList;

import javax.xml.XMLConstants;
import javax.xml.parsers.DocumentBuilderFactory;
import java.io.InputStream;
import java.util.Collections;
import java.util.LinkedHashMap;
import java.util.Map;

/**
 * All user-visible texts of the application, loaded from an XML file in this package
 * (e.g. {@code german.xml}):
 *
 * <pre>{@code
 * <texts language="de" name="Deutsch">
 *   <text key="common.cancel">Abbrechen</text>
 *   <text key="anniversary.birth">{0} ({1}ter)</text>
 * </texts>
 * }</pre>
 * Placeholders {@code {0}}, {@code {1}}, … are replaced by the arguments of
 * {@link #get(String, Object...)}; {@code \n} in a text is a line break. Texts missing in the
 * chosen language fall back to German; unknown keys show the key itself, so a gap is visible
 * but never crashes the program.
 */
public final class Texts {

    /** File of the default language; every key must exist in it. */
    public static final String DEFAULT_FILE = "german.xml";

    private static Map<String, String> fallback;
    private static Map<String, String> texts;

    private Texts() {
    }

    /** Switches to the language in {@code file} (a file in this package); call before building the UI. */
    public static synchronized void use(String file) {
        texts = DEFAULT_FILE.equals(file) ? defaults() : load(file);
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
     */
    public static String count(String key, long n, Object... args) {
        Object[] all = new Object[args.length + 1];
        all[0] = n;
        System.arraycopy(args, 0, all, 1, args.length);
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
            texts = defaults();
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
