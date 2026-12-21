package cjherm.familytreeviewer.ui.common;

import cjherm.familytreeviewer.chronicle.ChronicleDocument;
import cjherm.familytreeviewer.config.AppSettings;
import cjherm.familytreeviewer.model.MediaType;
import cjherm.familytreeviewer.texts.Texts;
import javafx.stage.FileChooser;
import javafx.stage.Window;

import java.io.File;
import java.nio.file.Files;
import java.nio.file.Path;
import java.util.HashSet;
import java.util.List;
import java.util.Set;

/**
 * File dialogs: open a chronicle or import a GEDCOM file, save a chronicle, export as GEDCOM,
 * choose media. They remember the directory used last.
 */
public final class ChronicleFileChooser {

    private static final FileChooser.ExtensionFilter ALL_SUPPORTED = new FileChooser.ExtensionFilter(
            Texts.get("fileChooser.chronikAndGedcom"), "*.chronik", "*.ged", "*.GED");
    private static final FileChooser.ExtensionFilter CHRONICLE = new FileChooser.ExtensionFilter(
            Texts.get("fileChooser.chronik"), "*.chronik");
    private static final FileChooser.ExtensionFilter GEDCOM = new FileChooser.ExtensionFilter(
            Texts.get("fileChooser.gedcom"), "*.ged", "*.GED");
    private static final FileChooser.ExtensionFilter ALL_FILES = new FileChooser.ExtensionFilter(
            Texts.get("fileChooser.allFiles"), "*.*");

    private ChronicleFileChooser() {
    }

    /**
     * Starts in the folder used last, else in the folder of all chronicles if it exists.
     *
     * @param chronicles the folder of all chronicles ({@code Documents\FamilyTreeViewer})
     * @return the chosen file, or {@code null} if the dialog was cancelled
     */
    public static File showOpenDialog(Window owner, Path chronicles) {
        FileChooser chooser = new FileChooser();
        chooser.setTitle(Texts.get("fileChooser.openTitle"));
        chooser.getExtensionFilters().addAll(ALL_SUPPORTED, CHRONICLE, GEDCOM, ALL_FILES);
        File last = AppSettings.getLastDirectory();
        chooser.setInitialDirectory(last != null ? last
                : Files.isDirectory(chronicles) ? chronicles.toFile() : null);

        File file = chooser.showOpenDialog(owner);
        if (file != null) {
            AppSettings.setLastDirectory(file.getParentFile());
        }
        return file;
    }

    /** Choice of one or more media files (images, audio, video). @return chosen files, empty on cancel */
    public static List<File> showMediaDialog(Window owner) {
        FileChooser chooser = new FileChooser();
        chooser.setTitle(Texts.get("fileChooser.addMediaTitle"));
        chooser.getExtensionFilters().addAll(
                filter(Texts.get("fileChooser.allMedia"), union(MediaType.IMAGE_EXTENSIONS, MediaType.AUDIO_EXTENSIONS,
                        MediaType.VIDEO_EXTENSIONS)),
                filter(Texts.get("fileChooser.images"), MediaType.IMAGE_EXTENSIONS),
                filter(Texts.get("mediaType.audio"), MediaType.AUDIO_EXTENSIONS),
                filter(Texts.get("mediaType.video"), MediaType.VIDEO_EXTENSIONS));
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
    public static File showImageDialog(Window owner, String title) {
        File file = imageChooser(title).showOpenDialog(owner);
        if (file != null) {
            AppSettings.setLastImageDirectory(file.getParentFile());
        }
        return file;
    }

    private static FileChooser imageChooser(String title) {
        FileChooser chooser = new FileChooser();
        chooser.setTitle(title);
        chooser.getExtensionFilters().add(filter(Texts.get("fileChooser.images"), MediaType.IMAGE_EXTENSIONS));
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
     * Save dialog for the export as a GEDCOM file ({@code .ged}). Starts in the directory of {@code suggestion}
     * with its name; if the extension is missing, it is added. Windows itself asks whether an existing file should
     * be replaced.
     *
     * @return the target file, or {@code null} on cancel
     */
    public static File showExportDialog(Window owner, File suggestion) {
        return showTargetDialog(owner, Texts.get("export.title"), suggestion, GEDCOM, ChronicleDocument.GEDCOM_EXTENSION);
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
