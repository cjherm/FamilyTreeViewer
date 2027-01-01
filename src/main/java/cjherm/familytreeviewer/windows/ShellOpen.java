package cjherm.familytreeviewer.windows;

import cjherm.familytreeviewer.log.Log;
import com.sun.jna.Native;
import com.sun.jna.Pointer;
import com.sun.jna.WString;
import com.sun.jna.win32.StdCallLibrary;

import java.nio.file.Files;
import java.nio.file.Path;
import java.util.Locale;

/**
 * Opens a file or folder like a double-click in Explorer. JavaFX's {@code HostServices} hands Windows a
 * {@code file:///} address instead of the path, and some programs are not started that way (found with PDFs and
 * Acrobat Reader).
 */
public final class ShellOpen {

    private static final int SW_SHOWNORMAL = 1;
    /** {@code ShellExecute} returns a number above this if it worked, otherwise an error code. */
    private static final long LAST_ERROR = 32;

    private ShellOpen() {
    }

    /** @return whether Windows opened it; {@code false} also if it does not exist or this is not Windows */
    public static boolean open(Path file) {
        if (!System.getProperty("os.name", "").toLowerCase(Locale.ROOT).startsWith("windows") || !Files.exists(file)) {
            return false;
        }
        try {
            Pointer result = Shell32.INSTANCE.ShellExecuteW(null, null,
                    new WString(file.toAbsolutePath().normalize().toString()), null, null, SW_SHOWNORMAL);
            long code = Pointer.nativeValue(result);
            if (code > LAST_ERROR) {
                return true;
            }
            Log.warn("app", "Windows could not open a file, code " + code);
        } catch (LinkageError | RuntimeException e) {
            Log.warn("app", "File not opened: native access failed", e);
        }
        return false;
    }

    private interface Shell32 extends StdCallLibrary {
        Shell32 INSTANCE = Native.load("shell32", Shell32.class);

        Pointer ShellExecuteW(Pointer window, WString verb, WString file, WString parameters, WString directory,
                              int show);
    }
}
