package cjherm.familytreeviewer.texts;

import cjherm.familytreeviewer.log.Log;

import java.io.IOException;
import java.nio.file.Path;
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
 * chosen language fall back to English ({@code default.xml}); unknown keys show the key itself,
 * so a gap is visible but never crashes the program.
 * <p>
 * Only English ({@code default.xml}) is part of the program itself. The other languages are
 * XML files in the folder {@code texts} next to {@code FamilyTreeViewer.exe} (copied there by the
 * build); every {@code *.xml} there is offered. The user can also add own language files
 * ({@link #importLanguage}); they are copied to {@code %LOCALAPPDATA%\FamilyTreeViewer\languages}. Texts of other languages that do not fit
 * the program (placeholders the English text does not have, lists with the wrong number of
 * entries) are dropped when loading and shown in English; keys the program does not know are
 * ignored. Reading and checking the files is done by {@link LanguageFiles}; this class looks the texts up.
 */
public final class Texts {

    /** File of the default language (English) and fallback for missing texts; every key must exist in it. */
    public static final String DEFAULT_FILE = "default.xml";

    /** System property with a language used until {@link #use} is called (set by the tests). */
    private static final String LANGUAGE_PROPERTY = "familytreeviewer.language";

    /**
     * A selectable language.
     *
     * @param id     file name of a shipped language, or {@code user:<file name>} for an added one
     * @param name   name of the language in that language, e.g. "Deutsch"
     * @param locale locale for number formats and the standard dialog buttons
     * @param path   language file, {@code null} for English inside the program
     */
    public record Language(String id, String name, Locale locale, Path path) {

        /** Whether the user added this language (it can be removed again). */
        public boolean isImported() {
            return id.startsWith(LanguageFiles.IMPORTED_PREFIX);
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

    private static final LanguageFiles FILES = new LanguageFiles(Texts::defaults);

    // Static on purpose: the language is chosen once at start and the texts are read everywhere; a changed
    // language takes effect after a restart. Nothing else caches texts in static fields.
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
                .orElse(LanguageFiles.defaultLanguage());
        try {
            texts = DEFAULT_FILE.equals(chosen.id()) ? defaults() : usable(LanguageFiles.read(chosen));
            language = chosen;
        } catch (Exception e) {
            Log.warn("app", "Language " + id + " not usable, English is used", e);
            texts = defaults();
            language = LanguageFiles.defaultLanguage();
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

    // --- Language files (see LanguageFiles) --------------------------------------

    /** English first, then the languages shipped in the {@code texts} folder, then the ones added by the user. */
    public static List<Language> languages() {
        return FILES.languages();
    }

    /** Folder of the languages shipped with the program, or {@code null} if it is unknown. */
    public static Path textsDirectory() {
        return LanguageFiles.textsDirectory();
    }

    /** Folder of the languages added by the user. */
    public static Path directory() {
        return LanguageFiles.directory();
    }

    /**
     * Checks whether {@code file} can be used as a language.
     *
     * @throws IOException with a message for the user if it is no language file for this program
     */
    public static Check inspect(Path file) throws IOException {
        return FILES.inspect(file);
    }

    /**
     * Messages for the language files that do not fit this program version: rejected files (not offered) and
     * incomplete ones (offered, missing texts appear in English). Reads the folders anew.
     */
    public static List<String> problems() {
        return FILES.problems();
    }

    /** Whether an added language with the same file name as {@code file} exists already. */
    public static boolean isImported(Path file) {
        return LanguageFiles.isImported(file);
    }

    /** Copies {@code file} into {@link #directory()} (replacing one with the same name) and returns its language. */
    public static Language importLanguage(Path file) throws IOException {
        return LanguageFiles.importLanguage(file);
    }

    /** Deletes an added language. */
    public static void removeLanguage(Language language) throws IOException {
        LanguageFiles.removeLanguage(language);
    }

    /** All texts of a language in file order, unchecked (for tests). */
    public static Map<String, String> load(Language language) {
        try {
            return LanguageFiles.read(language);
        } catch (Exception e) {
            throw new IllegalStateException("Language " + language.id() + " cannot be read", e);
        }
    }

    /** All texts of a language file inside the program ({@code default.xml}) in file order, unchecked. */
    public static Map<String, String> load(String file) {
        return LanguageFiles.readResource(file);
    }

    /** Attribute {@code attribute} of the root element of a built-in language file, e.g. {@code name}. */
    public static String attribute(String file, String attribute) {
        return LanguageFiles.attribute(file, attribute);
    }

    /** The texts of another language that fit the program (see {@link LanguageFiles#usable}). */
    static Map<String, String> usable(Map<String, String> raw) {
        return FILES.usable(raw);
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
}
