package de.familytreeviewer;

import java.io.File;
import java.util.prefs.Preferences;

/**
 * Dauerhaft gespeicherte Benutzereinstellungen (unter Windows in der Registry,
 * HKEY_CURRENT_USER\Software\JavaSoft\Prefs\de\familytreeviewer).
 */
public final class AppSettings {

    private static final String LAST_DIRECTORY = "lastDirectory";
    private static final String LAST_FILE = "lastFile";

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
}
