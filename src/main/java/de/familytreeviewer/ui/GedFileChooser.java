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
        FileChooser chooser = new FileChooser();
        chooser.setTitle("GEDCOM-Datei öffnen");
        chooser.getExtensionFilters().addAll(
                new FileChooser.ExtensionFilter("GEDCOM-Dateien (*.ged)", "*.ged", "*.GED"),
                new FileChooser.ExtensionFilter("Alle Dateien", "*.*"));
        chooser.setInitialDirectory(AppSettings.getLastDirectory());

        File file = chooser.showOpenDialog(owner);
        if (file != null) {
            AppSettings.setLastDirectory(file.getParentFile());
        }
        return file;
    }
}
