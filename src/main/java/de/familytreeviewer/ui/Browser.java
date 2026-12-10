package de.familytreeviewer.ui;

import javafx.application.HostServices;

/** Öffnet Adressen im Standardbrowser. */
public final class Browser {

    private static HostServices hostServices;

    private Browser() {
    }

    /** Einmal beim Programmstart aufrufen. */
    public static void init(HostServices services) {
        hostServices = services;
    }

    static void open(String url) {
        if (hostServices != null) {
            hostServices.showDocument(url);
        }
    }
}
