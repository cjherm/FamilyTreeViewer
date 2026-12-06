package de.familytreeviewer.ui;

import de.familytreeviewer.AppSettings;
import javafx.stage.FileChooser;
import javafx.stage.Window;

import java.io.File;

/** Öffnen-Dialog für GEDCOM-Dateien, der sich das zuletzt verwendete Verzeichnis merkt. */
final class GedFileChooser {

    private GedFileChooser() {
    }

    /** @return die gewählte Datei, oder {@code null}, wenn der Dialog abgebrochen wurde */
    static File showOpenDialog(Window owner) {
        FileChooser chooser = createChooser("GEDCOM-Datei öffnen");
        chooser.setInitialDirectory(AppSettings.getLastDirectory());

        File file = chooser.showOpenDialog(owner);
        if (file != null) {
            AppSettings.setLastDirectory(file.getParentFile());
        }
        return file;
    }

    /**
     * Speichern-Dialog, der im Verzeichnis von {@code suggestion} mit deren Namen startet.
     * Ob eine vorhandene Datei ersetzt werden soll, fragt Windows selbst nach.
     *
     * @return die gewählte Datei (mit Endung .ged), oder {@code null} bei Abbruch
     */
    static File showSaveDialog(Window owner, File suggestion) {
        FileChooser chooser = createChooser("GEDCOM-Datei speichern unter");
        File dir = suggestion.getParentFile();
        chooser.setInitialDirectory(dir != null && dir.isDirectory() ? dir : AppSettings.getLastDirectory());
        chooser.setInitialFileName(suggestion.getName());

        File file = chooser.showSaveDialog(owner);
        if (file == null) {
            return null;
        }
        if (!file.getName().toLowerCase().endsWith(".ged")) {
            file = new File(file.getParentFile(), file.getName() + ".ged");
        }
        AppSettings.setLastDirectory(file.getParentFile());
        return file;
    }

    private static FileChooser createChooser(String title) {
        FileChooser chooser = new FileChooser();
        chooser.setTitle(title);
        chooser.getExtensionFilters().addAll(
                new FileChooser.ExtensionFilter("GEDCOM-Dateien (*.ged)", "*.ged", "*.GED"),
                new FileChooser.ExtensionFilter("Alle Dateien", "*.*"));
        return chooser;
    }
}
