package cjherm.familytreeviewer.ui;

import cjherm.familytreeviewer.AppSettings;
import cjherm.familytreeviewer.model.ChronikDocument;
import cjherm.familytreeviewer.model.MediaType;
import javafx.stage.FileChooser;
import javafx.stage.Window;

import java.io.File;
import java.util.HashSet;
import java.util.List;
import java.util.Set;

/**
 * File dialogs: open a chronik or import a GEDCOM file, save a chronik, export as GEDCOM,
 * choose media. They remember the directory used last.
 */
final class ChronikFileChooser {

    private static final FileChooser.ExtensionFilter ALL_SUPPORTED = new FileChooser.ExtensionFilter(
            "Chronik und GEDCOM (*.chronik, *.ged)", "*.chronik", "*.ged", "*.GED");
    private static final FileChooser.ExtensionFilter CHRONIK = new FileChooser.ExtensionFilter(
            "Chronik (*.chronik)", "*.chronik");
    private static final FileChooser.ExtensionFilter GEDCOM = new FileChooser.ExtensionFilter(
            "GEDCOM-Datei (*.ged)", "*.ged", "*.GED");
    private static final FileChooser.ExtensionFilter ALL_FILES = new FileChooser.ExtensionFilter(
            "Alle Dateien", "*.*");

    private ChronikFileChooser() {
    }

    /** @return the chosen file, or {@code null} if the dialog was cancelled */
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

    /** Choice of one or more media files (images, audio, video). @return chosen files, empty on cancel */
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

    /** Choice of exactly one image. @return chosen file, or {@code null} on cancel */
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

    /** Filter "Bilder (*.bmp, *.gif, …)". */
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
     * Save dialog for chroniks. Starts in the directory of {@code suggestion} with its name;
     * if the extension is missing, {@code .chronik} is added. Windows itself asks whether an
     * existing file should be replaced.
     *
     * @return the target file, or {@code null} on cancel
     */
    static File showSaveDialog(Window owner, File suggestion) {
        return showTargetDialog(owner, "Speichern unter", suggestion, CHRONIK, ChronikDocument.CHRONIK_EXTENSION);
    }

    /** Like {@link #showSaveDialog}, but for the export as a GEDCOM file ({@code .ged}). */
    static File showExportDialog(Window owner, File suggestion) {
        return showTargetDialog(owner, "Als GEDCOM exportieren", suggestion, GEDCOM, ChronikDocument.GEDCOM_EXTENSION);
    }

    private static File showTargetDialog(Window owner, String title, File suggestion,
                                         FileChooser.ExtensionFilter filter, String extension) {
        FileChooser chooser = new FileChooser();
        chooser.setTitle(title);
        chooser.getExtensionFilters().add(filter);
        File dir = suggestion.getParentFile();
        chooser.setInitialDirectory(dir != null && dir.isDirectory() ? dir : AppSettings.getLastDirectory());
        chooser.setInitialFileName(suggestion.getName());

        File file = chooser.showSaveDialog(owner);
        if (file == null) {
            return null;
        }
        if (!file.getName().toLowerCase().endsWith(extension)) {
            file = new File(file.getParentFile(), file.getName() + extension);
        }
        AppSettings.setLastDirectory(file.getParentFile());
        return file;
    }
}
