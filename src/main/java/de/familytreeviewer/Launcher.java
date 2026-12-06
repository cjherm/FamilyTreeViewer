package de.familytreeviewer;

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
        FamilyTreeViewerApp.main(args);
    }
}
