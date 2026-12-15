package de.familytreeviewer;

import de.familytreeviewer.model.EditHistory;
import de.familytreeviewer.model.NameDays;
import de.familytreeviewer.ui.MapService;
import de.familytreeviewer.ui.Theme;

import java.io.File;
import java.nio.charset.StandardCharsets;
import java.nio.file.Path;
import java.security.MessageDigest;
import java.security.NoSuchAlgorithmException;
import java.util.HexFormat;
import java.util.Locale;
import java.util.prefs.Preferences;

/**
 * Dauerhaft gespeicherte Benutzereinstellungen (unter Windows in der Registry,
 * HKEY_CURRENT_USER\Software\JavaSoft\Prefs\de\familytreeviewer).
 */
public final class AppSettings {

    private static final String LAST_DIRECTORY = "lastDirectory";
    private static final String LAST_FILE = "lastFile";
    private static final String LAST_IMAGE_DIRECTORY = "lastImageDirectory";
    private static final String OPEN_LAST_FILE_ON_STARTUP = "openLastFileOnStartup";
    private static final String MAX_UNDO_STEPS = "maxUndoSteps";
    private static final String THEME = "theme";
    private static final String NAME_DAYS = "nameDays";
    private static final String NAME_DAY_CALENDAR = "nameDayCalendar";
    private static final String MAP_SERVICE = "mapService";
    private static final String FILE_ASSOCIATION = "fileAssociation";
    private static final String REGISTERED_EXECUTABLE = "registeredExecutable";
    private static final String PERSON_LIST_VISIBLE = "personListVisible";
    private static final String PERSON_LIST_BOUNDS = "personListBounds";
    /** Unterknoten: zuletzt gewählte Person je Chronik (Schlüssel = Hash des Dateipfads). */
    private static final String LAST_PERSONS = "lastPersons";

    /** Erlaubter Bereich für die Anzahl der Rückgängig-Schritte. */
    public static final int MIN_UNDO_STEPS_SETTING = 1;
    public static final int MAX_UNDO_STEPS_SETTING = 500;

    private static final Preferences PREFS = Preferences.userNodeForPackage(AppSettings.class);

    private AppSettings() {
    }

    /** Zuletzt im Öffnen-Dialog verwendetes Verzeichnis, falls es noch existiert. */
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

    /** Zuletzt erfolgreich geöffnete GEDCOM-Datei, falls sie noch existiert. */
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

    /** Zuletzt beim Hinzufügen von Bildern verwendetes Verzeichnis, falls es noch existiert. */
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

    // --- Einstellungen-Dialog ---------------------------------------------

    /** Beim Programmstart die zuletzt geöffnete Chronik direkt öffnen (Standard: nein). */
    public static boolean isOpenLastFileOnStartup() {
        return PREFS.getBoolean(OPEN_LAST_FILE_ON_STARTUP, false);
    }

    public static void setOpenLastFileOnStartup(boolean value) {
        PREFS.putBoolean(OPEN_LAST_FILE_ON_STARTUP, value);
    }

    /** Maximale Anzahl Rückgängig-Schritte (Standard: {@link EditHistory#MAX_UNDO_STEPS}). */
    public static int getMaxUndoSteps() {
        int value = PREFS.getInt(MAX_UNDO_STEPS, EditHistory.MAX_UNDO_STEPS);
        return Math.max(MIN_UNDO_STEPS_SETTING, Math.min(MAX_UNDO_STEPS_SETTING, value));
    }

    public static void setMaxUndoSteps(int value) {
        PREFS.putInt(MAX_UNDO_STEPS, value);
    }

    /** Farbschema der Oberfläche (Standard: hell; unbekannte Werte ebenfalls hell). */
    public static Theme getTheme() {
        try {
            return Theme.valueOf(PREFS.get(THEME, Theme.LIGHT.name()));
        } catch (IllegalArgumentException e) {
            return Theme.LIGHT;
        }
    }

    public static void setTheme(Theme theme) {
        PREFS.put(THEME, theme.name());
    }

    /** Namenstage verwenden (Standard: ja). */
    /** Ob {@code .chronik} bei Windows angemeldet sein soll (Standard: ja), siehe {@link FileAssociation}. */
    public static boolean isFileAssociationEnabled() {
        return PREFS.getBoolean(FILE_ASSOCIATION, true);
    }

    public static void setFileAssociationEnabled(boolean value) {
        PREFS.putBoolean(FILE_ASSOCIATION, value);
    }

    /** Die .exe, für die {@code .chronik} zuletzt angemeldet wurde, oder {@code null}. */
    static String getRegisteredExecutable() {
        return PREFS.get(REGISTERED_EXECUTABLE, null);
    }

    static void setRegisteredExecutable(String path) {
        if (path == null) {
            PREFS.remove(REGISTERED_EXECUTABLE);
        } else {
            PREFS.put(REGISTERED_EXECUTABLE, path);
        }
    }

    public static boolean isNameDaysEnabled() {
        return PREFS.getBoolean(NAME_DAYS, true);
    }

    public static void setNameDaysEnabled(boolean value) {
        PREFS.putBoolean(NAME_DAYS, value);
    }

    /** Gewählter Namenstagskalender (Standard und bei unbekannten Werten: polnisch). */
    public static NameDays.Calendar getNameDayCalendar() {
        try {
            return NameDays.Calendar.valueOf(PREFS.get(NAME_DAY_CALENDAR, NameDays.Calendar.POLISH.name()));
        } catch (IllegalArgumentException e) {
            return NameDays.Calendar.POLISH;
        }
    }

    public static void setNameDayCalendar(NameDays.Calendar calendar) {
        PREFS.put(NAME_DAY_CALENDAR, calendar.name());
    }

    /** Kartendienst für Orte (Standard und bei unbekannten Werten: OpenStreetMap). */
    public static MapService getMapService() {
        try {
            return MapService.valueOf(PREFS.get(MAP_SERVICE, MapService.OPENSTREETMAP.name()));
        } catch (IllegalArgumentException e) {
            return MapService.OPENSTREETMAP;
        }
    }

    public static void setMapService(MapService service) {
        PREFS.put(MAP_SERVICE, service.name());
    }

    /** Ob das Fenster mit der Personenliste geöffnet wird (Standard: ja). */
    public static boolean isPersonListVisible() {
        return PREFS.getBoolean(PERSON_LIST_VISIBLE, true);
    }

    public static void setPersonListVisible(boolean value) {
        PREFS.putBoolean(PERSON_LIST_VISIBLE, value);
    }

    /** Letzte Position und Größe des Personenlisten-Fensters {x, y, Breite, Höhe}, oder {@code null}. */
    public static double[] getPersonListBounds() {
        String value = PREFS.get(PERSON_LIST_BOUNDS, null);
        if (value == null) {
            return null;
        }
        String[] parts = value.split(";");
        if (parts.length != 4) {
            return null;
        }
        try {
            double[] bounds = new double[4];
            for (int i = 0; i < 4; i++) {
                bounds[i] = Double.parseDouble(parts[i]);
            }
            return bounds[2] > 0 && bounds[3] > 0 ? bounds : null;
        } catch (NumberFormatException e) {
            return null;
        }
    }

    public static void setPersonListBounds(double x, double y, double width, double height) {
        PREFS.put(PERSON_LIST_BOUNDS, String.format(Locale.ROOT, "%.0f;%.0f;%.0f;%.0f", x, y, width, height));
    }

    /** ID der zuletzt gewählten Person in dieser Chronik, oder {@code null}. */
    public static String getLastPerson(Path file) {
        return PREFS.node(LAST_PERSONS).get(key(file), null);
    }

    public static void setLastPerson(Path file, String personId) {
        PREFS.node(LAST_PERSONS).put(key(file), personId);
    }

    /** Schlüssel für eine Datei: Preferences-Schlüssel dürfen höchstens 80 Zeichen lang sein. */
    private static String key(Path file) {
        String path = file.toAbsolutePath().normalize().toString().toLowerCase(Locale.ROOT);
        try {
            byte[] hash = MessageDigest.getInstance("SHA-1").digest(path.getBytes(StandardCharsets.UTF_8));
            return HexFormat.of().formatHex(hash);
        } catch (NoSuchAlgorithmException e) {
            throw new IllegalStateException(e);
        }
    }
}
