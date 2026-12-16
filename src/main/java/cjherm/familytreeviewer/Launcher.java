package cjherm.familytreeviewer;

import java.util.Locale;

/**
 * Entry point of the application.
 * <p>
 * Deliberately not a subclass of {@link javafx.application.Application}: this way JavaFX
 * also starts when it is on the classpath instead of the module path (as in the jpackage
 * build).
 */
public final class Launcher {

    private Launcher() {
    }

    public static void main(String[] args) {
        // UI always in German, even on English Windows: affects, among others, the
        // standard dialog buttons („Abbrechen“) and the context menu in text fields.
        Locale.setDefault(Locale.GERMANY);
        FamilyTreeViewerApp.main(args);
    }
}
