package de.familytreeviewer.ui;

import de.familytreeviewer.AppSettings;
import de.familytreeviewer.model.ChronikDocument;
import de.familytreeviewer.model.MediaType;
import de.familytreeviewer.model.ChronikDocument.Format;
import javafx.stage.FileChooser;
import javafx.stage.Window;

import java.io.File;
import java.util.HashSet;
import java.util.List;
import java.util.Set;

/**
 * Öffnen- und Speichern-Dialoge für Chroniken und GEDCOM-Dateien; merken sich das
 * zuletzt verwendete Verzeichnis.
 */
final class ChronikFileChooser {

    /** Gewählte Zieldatei samt Format. */
    record Target(File file, Format format) {
    }

    private static final FileChooser.ExtensionFilter ALL_SUPPORTED = new FileChooser.ExtensionFilter(
            "Chronik und GEDCOM (*.chronik, *.ged)", "*.chronik", "*.ged", "*.GED");
    private static final FileChooser.ExtensionFilter CHRONIK = new FileChooser.ExtensionFilter(
            "Chronik (*.chronik)", "*.chronik");
    private static final FileChooser.ExtensionFilter GEDCOM = new FileChooser.ExtensionFilter(
            "GEDCOM – nur Stammbaum (*.ged)", "*.ged", "*.GED");
    private static final FileChooser.ExtensionFilter ALL_FILES = new FileChooser.ExtensionFilter(
            "Alle Dateien", "*.*");

    private ChronikFileChooser() {
    }

    /** @return die gewählte Datei, oder {@code null}, wenn der Dialog abgebrochen wurde */
    static File showOpenDialog(Window owner) {
        FileChooser chooser = new FileChooser();
        chooser.setTitle("Chronik oder GEDCOM-Datei öffnen");
        chooser.getExtensionFilters().addAll(ALL_SUPPORTED, CHRONIK, GEDCOM, ALL_FILES);
        chooser.setInitialDirectory(AppSettings.getLastDirectory());

        File file = chooser.showOpenDialog(owner);
        if (file != null) {
            AppSettings.setLastDirectory(file.getParentFile());
        }
        return file;
    }

    /** Auswahl eines oder mehrerer Medien (Bilder, Audio, Video). @return gewählte Dateien, leer bei Abbruch */
    static List<File> showMediaDialog(Window owner) {
        FileChooser chooser = new FileChooser();
        chooser.setTitle("Medien hinzufügen");
        chooser.getExtensionFilters().addAll(
                filter("Alle Medien", union(MediaType.IMAGE_EXTENSIONS, MediaType.AUDIO_EXTENSIONS,
                        MediaType.VIDEO_EXTENSIONS)),
                filter("Bilder", MediaType.IMAGE_EXTENSIONS),
                filter("Audio", MediaType.AUDIO_EXTENSIONS),
                filter("Video", MediaType.VIDEO_EXTENSIONS));
        File dir = AppSettings.getLastImageDirectory();
        chooser.setInitialDirectory(dir != null ? dir : AppSettings.getLastDirectory());
        List<File> files = chooser.showOpenMultipleDialog(owner);
        if (files == null || files.isEmpty()) {
            return List.of();
        }
        AppSettings.setLastImageDirectory(files.get(0).getParentFile());
        return files;
    }

    /** Auswahl genau eines Bildes. @return gewählte Datei, oder {@code null} bei Abbruch */
    static File showImageDialog(Window owner, String title) {
        File file = imageChooser(title).showOpenDialog(owner);
        if (file != null) {
            AppSettings.setLastImageDirectory(file.getParentFile());
        }
        return file;
    }

    private static FileChooser imageChooser(String title) {
        FileChooser chooser = new FileChooser();
        chooser.setTitle(title);
        chooser.getExtensionFilters().add(filter("Bilder", MediaType.IMAGE_EXTENSIONS));
        File dir = AppSettings.getLastImageDirectory();
        chooser.setInitialDirectory(dir != null ? dir : AppSettings.getLastDirectory());
        return chooser;
    }

    /** Filter „Bilder (*.bmp, *.gif, …)“. */
    private static FileChooser.ExtensionFilter filter(String name, Set<String> extensions) {
        List<String> patterns = MediaType.sorted(extensions).stream().map(e -> "*" + e).toList();
        return new FileChooser.ExtensionFilter(name + " (" + String.join(", ", patterns) + ")", patterns);
    }

    @SafeVarargs
    private static Set<String> union(Set<String>... sets) {
        Set<String> result = new HashSet<>();
        for (Set<String> s : sets) {
            result.addAll(s);
        }
        return result;
    }

    /**
     * Speichern-Dialog mit Auswahl des Formats. Startet im Verzeichnis von
     * {@code suggestion} mit deren Namen. Ob eine vorhandene Datei ersetzt werden soll,
     * fragt Windows selbst nach.
     *
     * @return Ziel und Format, oder {@code null} bei Abbruch
     */
    static Target showSaveDialog(Window owner, File suggestion, Format suggestedFormat) {
        FileChooser chooser = new FileChooser();
        chooser.setTitle("Speichern unter");
        chooser.getExtensionFilters().addAll(CHRONIK, GEDCOM);
        chooser.setSelectedExtensionFilter(suggestedFormat == Format.GEDCOM ? GEDCOM : CHRONIK);
        File dir = suggestion.getParentFile();
        chooser.setInitialDirectory(dir != null && dir.isDirectory() ? dir : AppSettings.getLastDirectory());
        chooser.setInitialFileName(suggestion.getName());

        File file = chooser.showSaveDialog(owner);
        if (file == null) {
            return null;
        }
        String name = file.getName().toLowerCase();
        Format format;
        if (name.endsWith(ChronikDocument.GEDCOM_EXTENSION)) {
            format = Format.GEDCOM;
        } else if (name.endsWith(ChronikDocument.CHRONIK_EXTENSION)) {
            format = Format.CHRONIK;
        } else {
            // Keine (bekannte) Endung eingegeben: nach gewähltem Dateityp ergänzen
            format = chooser.getSelectedExtensionFilter() == GEDCOM ? Format.GEDCOM : Format.CHRONIK;
            String extension = format == Format.GEDCOM
                    ? ChronikDocument.GEDCOM_EXTENSION : ChronikDocument.CHRONIK_EXTENSION;
            file = new File(file.getParentFile(), file.getName() + extension);
        }
        AppSettings.setLastDirectory(file.getParentFile());
        return new Target(file, format);
    }
}
