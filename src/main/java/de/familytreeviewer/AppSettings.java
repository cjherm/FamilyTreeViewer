package de.familytreeviewer;

import java.io.File;
import java.util.prefs.Preferences;

/**
 * Dauerhaft gespeicherte Benutzereinstellungen (unter Windows in der Registry,
 * HKEY_CURRENT_USER\Software\JavaSoft\Prefs\de\familytreeviewer).
 */
public final class AppSettings {

    private static final String LAST_DIRECTORY = "lastDirectory";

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
}
