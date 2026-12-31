package cjherm.familytreeviewer.config;

import cjherm.familytreeviewer.log.Log;
import cjherm.familytreeviewer.model.ChroniclePreferences;
import cjherm.familytreeviewer.model.EditHistory;
import cjherm.familytreeviewer.model.NameDays;
import cjherm.familytreeviewer.texts.Texts;

import java.io.File;
import java.nio.charset.StandardCharsets;
import java.security.MessageDigest;
import java.security.NoSuchAlgorithmException;
import java.util.HexFormat;
import java.util.LinkedHashSet;
import java.util.Set;
import java.util.prefs.Preferences;

/**
 * Persistent user settings (on Windows in the registry,
 * HKEY_CURRENT_USER\Software\JavaSoft\Prefs\cjherm\familytreeviewer).
 */
public final class AppSettings {

    private static final String LAST_DIRECTORY = "lastDirectory";
    private static final String LAST_FILE = "lastFile";
    private static final String LAST_IMAGE_DIRECTORY = "lastImageDirectory";
    private static final String OPEN_LAST_FILE_ON_STARTUP = "openLastFileOnStartup";
    /** The bookmark: file of the chronicle and ID of the person shown at start (since 2026-12-30). */
    private static final String BOOKMARK_FILE = "bookmarkFile";
    private static final String BOOKMARK_PERSON = "bookmarkPerson";
    private static final String MAX_UNDO_STEPS = "maxUndoSteps";
    private static final String MAX_LOG_FILES = "maxLogFiles";
    private static final String DETAILED_LOGGING = "detailedLogging";
    private static final String NAME_DAYS = "nameDays";
    private static final String NAME_DAY_CALENDAR = "nameDayCalendar";
    /** Former setting for the map service of browser links; removed, the value is deleted. */
    private static final String OBSOLETE_MAP_SERVICE = "mapService";
    /** Former setting for the colour scheme (light/dark); there is only one look since 2026-12-20. */
    private static final String OBSOLETE_THEME = "theme";
    /** Former settings for the generations on the family tree page; it always shows all since 2026-12-30. */
    private static final String OBSOLETE_TREE_GENERATIONS_UP = "treeGenerationsUp";
    private static final String OBSOLETE_TREE_GENERATIONS_DOWN = "treeGenerationsDown";
    private static final String LANGUAGE = "language";
    private static final String FILE_ASSOCIATION = "fileAssociation";
    private static final String AUTO_UPDATE_CHECK = "autoUpdateCheck";
    private static final String ONLINE_ALLOWED = "onlineAllowed";
    private static final String ONLINE_MAP = "onlineMap";
    private static final String PLACE_SEARCH = "placeSearch";
    private static final String ON_THIS_DAY = "onThisDay";
    private static final String LIFE_TEXT = "lifeText";
    private static final String REGISTERED_EXECUTABLE = "registeredExecutable";
    /**
     * Child node: last selected person per chronicle (key = the chronicle's ID, which for a file without one is the
     * hash of its path, the key used before 2026-12-21).
     */
    private static final String LAST_PERSONS = "lastPersons";
    /** Child node: the two pages last shown per chronicle, "LEFT,RIGHT" (page names; key = the chronicle's ID). */
    private static final String LAST_PAGES = "lastPages";
    /** Child node: the persons chosen for the calendar per chronicle, their IDs separated by "," (since 2026-12-21). */
    private static final String CALENDAR_PERSONS = "calendarPersons";

    /** Child node: the day "On this day" was last shown by itself per chronicle, e.g. "2026-12-28" (since 2026-12-28). */
    private static final String ON_THIS_DAY_SHOWN = "onThisDayShown";

    /** Allowed range for the number of undo steps. */
    public static final int MIN_UNDO_STEPS_SETTING = 1;
    public static final int MAX_UNDO_STEPS_SETTING = 500;

    /** Number of log files kept (one per program start): default and allowed range. */
    public static final int DEFAULT_LOG_FILES = 20;
    public static final int MIN_LOG_FILES_SETTING = 1;
    public static final int MAX_LOG_FILES_SETTING = 999;

    /**
     * Settings node in the registry ({@code HKCU\Software\JavaSoft\Prefs\cjherm\familytreeviewer}). A fixed path,
     * not derived from the package, so moving this class never loses the user's settings.
     */
    private static final String NODE = "/cjherm/familytreeviewer";

    /** Settings node of versions before the package was renamed (copied over once). */
    private static final String LEGACY_NODE = "/de/familytreeviewer";

    /** For tests: another settings node (path below the user root), so the real settings stay untouched. */
    private static final String NODE_PROPERTY = "familytreeviewer.prefs";

    private static final Preferences PREFS = System.getProperty(NODE_PROPERTY) != null
            ? Preferences.userRoot().node(System.getProperty(NODE_PROPERTY))
            : migrated(Preferences.userRoot().node(NODE));

    static {
        PREFS.remove(OBSOLETE_MAP_SERVICE);
        PREFS.remove(OBSOLETE_THEME);
        PREFS.remove(OBSOLETE_TREE_GENERATIONS_UP);
        PREFS.remove(OBSOLETE_TREE_GENERATIONS_DOWN);
    }

    private AppSettings() {
    }

    /**
     * Copies the settings from {@link #LEGACY_NODE} into {@code prefs} if {@code prefs} is still
     * empty, so the package rename keeps the user's settings. Errors are ignored.
     */
    private static Preferences migrated(Preferences prefs) {
        try {
            Preferences root = Preferences.userRoot();
            if (prefs.keys().length > 0 || prefs.childrenNames().length > 0
                    || !root.nodeExists(LEGACY_NODE)) {
                return prefs;
            }
            copy(root.node(LEGACY_NODE), prefs);
            prefs.flush();
        } catch (Exception e) {
            // start with default settings
            Log.warn("settings", "Old settings could not be taken over", e);
        }
        return prefs;
    }

    private static void copy(Preferences from, Preferences to) throws Exception {
        for (String key : from.keys()) {
            to.put(key, from.get(key, ""));
        }
        for (String child : from.childrenNames()) {
            copy(from.node(child), to.node(child));
        }
    }

    /** Directory last used in the open dialog, if it still exists. */
    public static File getLastDirectory() {
        String path = PREFS.get(LAST_DIRECTORY, null);
        if (path == null) {
            return null;
        }
        File dir = new File(path);
        return dir.isDirectory() ? dir : null;
    }

    public static void setLastDirectory(File directory) {
        if (directory != null) {
            PREFS.put(LAST_DIRECTORY, directory.getAbsolutePath());
        }
    }

    /** GEDCOM file last opened successfully, if it still exists. */
    public static File getLastFile() {
        String path = PREFS.get(LAST_FILE, null);
        if (path == null) {
            return null;
        }
        File file = new File(path);
        return file.isFile() ? file : null;
    }

    public static void setLastFile(File file) {
        if (file != null) {
            PREFS.put(LAST_FILE, file.getAbsolutePath());
        }
    }

    /** Directory last used when adding images, if it still exists. */
    public static File getLastImageDirectory() {
        String path = PREFS.get(LAST_IMAGE_DIRECTORY, null);
        File dir = path == null ? null : new File(path);
        return dir != null && dir.isDirectory() ? dir : null;
    }

    public static void setLastImageDirectory(File directory) {
        if (directory != null) {
            PREFS.put(LAST_IMAGE_DIRECTORY, directory.getAbsolutePath());
        }
    }

    // --- Settings dialog ---------------------------------------------

    /** Open the last chronicle directly on startup (default: no). */
    public static boolean isOpenLastFileOnStartup() {
        return PREFS.getBoolean(OPEN_LAST_FILE_ON_STARTUP, false);
    }

    /** Switching it off also removes the bookmark, because it only works at start. */
    public static void setOpenLastFileOnStartup(boolean value) {
        PREFS.putBoolean(OPEN_LAST_FILE_ON_STARTUP, value);
        if (!value) {
            PREFS.remove(BOOKMARK_FILE);
            PREFS.remove(BOOKMARK_PERSON);
        }
    }

    /** The ribbon in the book: this person of this chronicle is shown when the program starts. */
    public record Bookmark(File file, String personId) {
    }

    /** The bookmark (there is only one for all chronicles), or {@code null}; its file may no longer exist. */
    public static Bookmark getBookmark() {
        String file = PREFS.get(BOOKMARK_FILE, null);
        String person = PREFS.get(BOOKMARK_PERSON, null);
        return file == null || person == null ? null : new Bookmark(new File(file), person);
    }

    /**
     * Sets the bookmark, replacing an earlier one, and switches on opening at start; {@code null} removes it and
     * switches that off.
     */
    public static void setBookmark(Bookmark bookmark) {
        setOpenLastFileOnStartup(bookmark != null);
        if (bookmark != null) {
            PREFS.put(BOOKMARK_FILE, bookmark.file().getAbsolutePath());
            PREFS.put(BOOKMARK_PERSON, bookmark.personId());
        }
    }

    /** Show "On this day" after opening a chronicle, once a day (default: yes). */
    public static boolean isOnThisDay() {
        return PREFS.getBoolean(ON_THIS_DAY, true);
    }

    public static void setOnThisDay(boolean value) {
        PREFS.putBoolean(ON_THIS_DAY, value);
    }

    /** Show the generated text about the person's life on the person page (default: yes). */
    public static boolean isLifeText() {
        return PREFS.getBoolean(LIFE_TEXT, true);
    }

    public static void setLifeText(boolean value) {
        PREFS.putBoolean(LIFE_TEXT, value);
    }

    /** The day (ISO format) "On this day" was last shown by itself for this chronicle, or {@code null}. */
    public static String getOnThisDayShown(String chronicleId) {
        return PREFS.node(ON_THIS_DAY_SHOWN).get(key(chronicleId), null);
    }

    public static void setOnThisDayShown(String chronicleId, String day) {
        PREFS.node(ON_THIS_DAY_SHOWN).put(key(chronicleId), day);
    }

    /** Maximum number of undo steps (default: {@link EditHistory#MAX_UNDO_STEPS}). */
    public static int getMaxUndoSteps() {
        int value = PREFS.getInt(MAX_UNDO_STEPS, EditHistory.MAX_UNDO_STEPS);
        return Math.max(MIN_UNDO_STEPS_SETTING, Math.min(MAX_UNDO_STEPS_SETTING, value));
    }

    public static void setMaxUndoSteps(int value) {
        PREFS.putInt(MAX_UNDO_STEPS, value);
    }

    /** How many log files are kept; older ones are deleted. */
    public static int getMaxLogFiles() {
        int value = PREFS.getInt(MAX_LOG_FILES, DEFAULT_LOG_FILES);
        return Math.max(MIN_LOG_FILES_SETTING, Math.min(MAX_LOG_FILES_SETTING, value));
    }

    public static void setMaxLogFiles(int value) {
        PREFS.putInt(MAX_LOG_FILES, value);
    }

    /** Detailed logging (also DEBUG entries); on by default, the user's wish, to find bugs early on. */
    public static boolean isDetailedLogging() {
        return PREFS.getBoolean(DETAILED_LOGGING, true);
    }

    public static void setDetailedLogging(boolean value) {
        PREFS.putBoolean(DETAILED_LOGGING, value);
    }

    /** The settings in one line for the log (no file names or other personal data). */
    public static String summary() {
        return "language=" + getLanguage() + ", openLastFile=" + isOpenLastFileOnStartup() + ", bookmark=" + (getBookmark() != null)
                + ", onThisDay=" + isOnThisDay() + ", lifeText=" + isLifeText() + ", maxUndo=" + getMaxUndoSteps()
                + ", nameDayDefaults=" + getChroniclePreferenceDefaults()
                + ", fileAssociation=" + isFileAssociationEnabled()
                + ", online=" + isOnlineAllowed() + " (map=" + isOnlineMap() + ", placeSearch=" + isPlaceSearch()
                + ", autoUpdateCheck=" + isAutoUpdateCheck() + ")"
                + ", maxLogFiles=" + getMaxLogFiles() + ", detailedLogging=" + isDetailedLogging();
    }

    /** Use name days (default: yes). */
    /** Whether {@code .chronik} should be registered with Windows (default: yes), see {@code windows.FileAssociation}. */
    public static boolean isFileAssociationEnabled() {
        return PREFS.getBoolean(FILE_ASSOCIATION, true);
    }

    public static void setFileAssociationEnabled(boolean value) {
        PREFS.putBoolean(FILE_ASSOCIATION, value);
    }

    /** Whether the program looks for a new version on GitHub at start (default: yes). */
    public static boolean isAutoUpdateCheck() {
        return PREFS.getBoolean(AUTO_UPDATE_CHECK, true);
    }

    public static void setAutoUpdateCheck(boolean value) {
        PREFS.putBoolean(AUTO_UPDATE_CHECK, value);
    }

    /** Main switch for all online functions (see {@code Http.Feature}); off = the program goes online for nothing. */
    public static boolean isOnlineAllowed() {
        return PREFS.getBoolean(ONLINE_ALLOWED, true);
    }

    public static void setOnlineAllowed(boolean value) {
        PREFS.putBoolean(ONLINE_ALLOWED, value);
    }

    /** Whether the map page loads map tiles from OpenStreetMap. */
    public static boolean isOnlineMap() {
        return PREFS.getBoolean(ONLINE_MAP, true);
    }

    public static void setOnlineMap(boolean value) {
        PREFS.putBoolean(ONLINE_MAP, value);
    }

    /** Whether the map looks up places without coordinates via Nominatim. */
    public static boolean isPlaceSearch() {
        return PREFS.getBoolean(PLACE_SEARCH, true);
    }

    public static void setPlaceSearch(boolean value) {
        PREFS.putBoolean(PLACE_SEARCH, value);
    }

    /** The .exe that {@code .chronik} was last registered for, or {@code null}. */
    public static String getRegisteredExecutable() {
        return PREFS.get(REGISTERED_EXECUTABLE, null);
    }

    public static void setRegisteredExecutable(String path) {
        if (path == null) {
            PREFS.remove(REGISTERED_EXECUTABLE);
        } else {
            PREFS.put(REGISTERED_EXECUTABLE, path);
        }
    }

    /**
     * The Chronicle Preferences a chronicle gets for values it does not store itself (a new one, or one from before
     * 2026-12-21): the name days as last chosen in any chronicle (before Chronicle Preferences existed these were the
     * program's name day settings, so older chronicles keep behaving as before); media are always copied into the
     * chronicle's folder unless the chronicle says otherwise (the user's default).
     */
    public static ChroniclePreferences getChroniclePreferenceDefaults() {
        return new ChroniclePreferences(PREFS.getBoolean(NAME_DAYS, true), getNameDayCalendar());
    }

    public static void setChroniclePreferenceDefaults(ChroniclePreferences preferences) {
        PREFS.putBoolean(NAME_DAYS, preferences.nameDays());
        PREFS.put(NAME_DAY_CALENDAR, preferences.calendar().name());
    }

    /** Last chosen name day calendar (default and for unknown values: Polish). */
    private static NameDays.Calendar getNameDayCalendar() {
        try {
            return NameDays.Calendar.valueOf(PREFS.get(NAME_DAY_CALENDAR, NameDays.Calendar.POLISH.name()));
        } catch (IllegalArgumentException e) {
            return NameDays.Calendar.POLISH;
        }
    }

    /** File of the chosen language in the texts folder (default: German); takes effect at the next start. */
    public static String getLanguage() {
        return PREFS.get(LANGUAGE, Texts.DEFAULT_FILE);
    }

    public static void setLanguage(String file) {
        PREFS.put(LANGUAGE, file);
    }

    /** ID of the person last selected in this chronicle (by its ID), or {@code null}. */
    public static String getLastPerson(String chronicleId) {
        return PREFS.node(LAST_PERSONS).get(key(chronicleId), null);
    }

    public static void setLastPerson(String chronicleId, String personId) {
        PREFS.node(LAST_PERSONS).put(key(chronicleId), personId);
    }

    /** The pages last shown in this chronicle as "LEFT,RIGHT" (names of the pages), or {@code null}. */
    public static String getLastPages(String chronicleId) {
        return PREFS.node(LAST_PAGES).get(key(chronicleId), null);
    }

    public static void setLastPages(String chronicleId, String pages) {
        PREFS.node(LAST_PAGES).put(key(chronicleId), pages);
    }

    /** The persons chosen for the calendar of this chronicle (their IDs), or {@code null} for all persons. */
    public static Set<String> getCalendarPersons(String chronicleId) {
        String stored = PREFS.node(CALENDAR_PERSONS).get(key(chronicleId), null);
        if (stored == null) {
            return null;
        }
        Set<String> ids = new LinkedHashSet<>();
        for (String id : stored.split(",")) {
            if (!id.isBlank()) {
                ids.add(id.trim());
            }
        }
        return ids;
    }

    /**
     * Remembers the persons chosen for the calendar; {@code null} = all persons. A choice too long for the Windows
     * settings (several thousand persons) is not remembered: the calendar then shows all persons at the next start.
     */
    public static void setCalendarPersons(String chronicleId, Set<String> personIds) {
        Preferences node = PREFS.node(CALENDAR_PERSONS);
        String value = personIds == null ? null : String.join(",", personIds);
        if (value == null || value.length() > Preferences.MAX_VALUE_LENGTH) {
            node.remove(key(chronicleId));
        } else {
            node.put(key(chronicleId), value);
        }
    }

    /**
     * Preferences key for a chronicle ID: the ID itself if it is the usual hex number, else its hash (keys must not
     * be longer than 80 characters; an ID in a file could have been edited by hand).
     */
    static String key(String chronicleId) {
        if (chronicleId.matches("[0-9a-f]{1,64}")) {
            return chronicleId;
        }
        try {
            byte[] hash = MessageDigest.getInstance("SHA-1").digest(chronicleId.getBytes(StandardCharsets.UTF_8));
            return HexFormat.of().formatHex(hash);
        } catch (NoSuchAlgorithmException e) {
            throw new IllegalStateException(e);
        }
    }
}
