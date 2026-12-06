package de.familytreeviewer;

import java.util.Locale;

/**
 * Einstiegspunkt der Anwendung.
 * <p>
 * Bewusst keine Unterklasse von {@link javafx.application.Application}: So startet
 * JavaFX auch dann, wenn es (wie im jpackage-Build) auf dem Classpath statt dem
 * Modulpfad liegt.
 */
public final class Launcher {

    private Launcher() {
    }

    public static void main(String[] args) {
        // Oberfläche immer auf Deutsch, auch auf englischem Windows: betrifft u. a.
        // Standard-Dialogbuttons („Abbrechen“) und das Rechtsklickmenü in Textfeldern.
        Locale.setDefault(Locale.GERMANY);
        FamilyTreeViewerApp.main(args);
    }
}
