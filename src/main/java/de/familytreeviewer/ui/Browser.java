package de.familytreeviewer.ui;

import javafx.application.HostServices;

/** Öffnet Adressen im Standardbrowser und Dateien mit dem Standardprogramm. */
public final class Browser {

    private static HostServices hostServices;

    private Browser() {
    }

    /** Einmal beim Programmstart aufrufen. */
    public static void init(HostServices services) {
        hostServices = services;
    }

    /** Öffnet eine Datei mit dem Standardprogramm von Windows. */
    static void openFile(java.nio.file.Path file) {
        open(file.toUri().toString());
    }

    static void open(String url) {
        if (hostServices != null) {
            hostServices.showDocument(url);
        }
    }
}
