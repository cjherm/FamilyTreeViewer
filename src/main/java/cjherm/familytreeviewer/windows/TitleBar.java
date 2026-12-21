package cjherm.familytreeviewer.windows;

import cjherm.familytreeviewer.log.Log;
import com.sun.jna.Native;
import com.sun.jna.Pointer;
import com.sun.jna.ptr.IntByReference;
import com.sun.jna.win32.StdCallLibrary;

import java.util.Locale;

/**
 * Colours the Windows title bars of the program's windows, so they fit the leather of the book look.
 * <p>
 * Windows 11 lets a program choose the colour of a window's title bar and of its title (Desktop Window Manager,
 * {@code DWMWA_CAPTION_COLOR} and {@code DWMWA_TEXT_COLOR}). Windows 10 only knows the dark title bar
 * ({@code DWMWA_USE_IMMERSIVE_DARK_MODE}), which is used there instead. Older versions keep their title bars. The
 * buttons, snapping and moving of the window stay those of Windows.
 * <p>
 * The functions are called through JNA. Its native part ({@code jnidispatch.dll}) lies in the program folder of
 * the built program, so nothing is unpacked into the temp folder at start. If JNA can't be loaded (or this is not
 * Windows), the title bars just stay as they are.
 */
public final class TitleBar {

    private static final int DWMWA_USE_IMMERSIVE_DARK_MODE = 20;
    /** Value of the dark mode attribute in Windows 10 builds before 20H1. */
    private static final int DWMWA_USE_IMMERSIVE_DARK_MODE_OLD = 19;
    private static final int DWMWA_CAPTION_COLOR = 35;
    private static final int DWMWA_TEXT_COLOR = 36;

    /** {@code false} once loading JNA failed or this is not Windows: then nothing is tried any more. */
    private static boolean available = System.getProperty("os.name", "").toLowerCase(Locale.ROOT).startsWith("windows");

    private TitleBar() {
    }

    /**
     * Colours the title bars of all top-level windows created by the calling thread (in JavaFX: the FX thread,
     * which creates every window). Windows already coloured just get the same colours again.
     *
     * @param caption colour of the bar as 0xRRGGBB
     * @param text    colour of the title as 0xRRGGBB
     */
    public static void colourThreadWindows(int caption, int text) {
        if (!available) {
            return;
        }
        try {
            int thread = Kernel32.INSTANCE.GetCurrentThreadId();
            User32.INSTANCE.EnumThreadWindows(thread, (window, data) -> {
                colour(window, caption, text);
                return true;
            }, null);
        } catch (LinkageError | RuntimeException e) {
            available = false;
            Log.warn("ui", "Title bars not coloured: native access failed", e);
        }
    }

    private static void colour(Pointer window, int caption, int text) {
        Dwmapi dwm = Dwmapi.INSTANCE;
        if (dwm.DwmSetWindowAttribute(window, DWMWA_CAPTION_COLOR, new IntByReference(colorRef(caption)), 4) == 0) {
            dwm.DwmSetWindowAttribute(window, DWMWA_TEXT_COLOR, new IntByReference(colorRef(text)), 4);
            return;
        }
        // Windows 10: no own colours, but a dark title bar
        if (dwm.DwmSetWindowAttribute(window, DWMWA_USE_IMMERSIVE_DARK_MODE, new IntByReference(1), 4) != 0) {
            dwm.DwmSetWindowAttribute(window, DWMWA_USE_IMMERSIVE_DARK_MODE_OLD, new IntByReference(1), 4);
        }
    }

    /** Windows' COLORREF is 0x00BBGGRR. */
    static int colorRef(int rgb) {
        return ((rgb & 0xFF) << 16) | (rgb & 0xFF00) | ((rgb >> 16) & 0xFF);
    }

    private interface Kernel32 extends StdCallLibrary {
        Kernel32 INSTANCE = Native.load("kernel32", Kernel32.class);

        int GetCurrentThreadId();
    }

    private interface User32 extends StdCallLibrary {
        User32 INSTANCE = Native.load("user32", User32.class);

        interface WindowCallback extends StdCallCallback {
            boolean callback(Pointer window, Pointer data);
        }

        boolean EnumThreadWindows(int thread, WindowCallback callback, Pointer data);
    }

    private interface Dwmapi extends StdCallLibrary {
        Dwmapi INSTANCE = Native.load("dwmapi", Dwmapi.class);

        int DwmSetWindowAttribute(Pointer window, int attribute, IntByReference value, int size);
    }
}
