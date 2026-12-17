package cjherm.familytreeviewer.ui.common;

import javafx.application.HostServices;

/** Opens addresses in the default browser and files with the default program. */
public final class Browser {

    /** Set once at start ({@link #init}): JavaFX only hands them to the {@code Application}. */
    private static HostServices hostServices;

    private Browser() {
    }

    /** Call once on startup. */
    public static void init(HostServices services) {
        hostServices = services;
    }

    /** Opens a file with the Windows default program. */
    public static void openFile(java.nio.file.Path file) {
        open(file.toUri().toString());
    }

    public static void open(String url) {
        if (hostServices != null) {
            hostServices.showDocument(url);
        }
    }
}
