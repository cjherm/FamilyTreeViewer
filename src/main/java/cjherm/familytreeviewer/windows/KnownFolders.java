package cjherm.familytreeviewer.windows;

import cjherm.familytreeviewer.log.Log;
import com.sun.jna.Native;
import com.sun.jna.Pointer;
import com.sun.jna.win32.StdCallLibrary;

import java.nio.file.Files;
import java.nio.file.Path;
import java.util.Locale;

/**
 * Folders whose place Windows decides: the user's "Documents" can be moved (e.g. by OneDrive or a company's
 * folder redirection), so it is asked for instead of assuming {@code C:\Users\<name>\Documents}.
 */
public final class KnownFolders {

    /** {@code CSIDL_PERSONAL}: the user's documents. */
    private static final int CSIDL_PERSONAL = 5;
    private static final int MAX_PATH = 260;

    private KnownFolders() {
    }

    /** The user's "Documents" folder; {@code <home>\Documents} if Windows cannot be asked. */
    public static Path documents() {
        Path fallback = Path.of(System.getProperty("user.home"), "Documents");
        if (!System.getProperty("os.name", "").toLowerCase(Locale.ROOT).startsWith("windows")) {
            return fallback;
        }
        try {
            char[] path = new char[MAX_PATH];
            if (Shell32.INSTANCE.SHGetFolderPathW(null, CSIDL_PERSONAL, null, 0, path) == 0) {
                Path documents = Path.of(Native.toString(path));
                if (Files.isDirectory(documents)) {
                    return documents;
                }
            }
            Log.warn("app", "Documents folder not found, using " + Log.path(fallback));
        } catch (LinkageError | RuntimeException e) {
            Log.warn("app", "Documents folder not found: native access failed", e);
        }
        return fallback;
    }

    private interface Shell32 extends StdCallLibrary {
        Shell32 INSTANCE = Native.load("shell32", Shell32.class);

        int SHGetFolderPathW(Pointer window, int folder, Pointer token, int flags, char[] path);
    }
}
