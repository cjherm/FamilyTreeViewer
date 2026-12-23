package cjherm.familytreeviewer.ui.common;

import cjherm.familytreeviewer.chronicle.ChronicleDocument;
import cjherm.familytreeviewer.config.AppSettings;
import cjherm.familytreeviewer.model.MediaType;
import cjherm.familytreeviewer.texts.Texts;
import javafx.stage.DirectoryChooser;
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
    private static final FileChooser.ExtensionFilter PDF = new FileChooser.ExtensionFilter(
            Texts.get("fileChooser.pdf"), "*.pdf");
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
        return showChronicleDialog(owner, Texts.get("fileChooser.openTitle"), chronicles);
    }

    /** Like {@link #showOpenDialog}, choosing a chronicle or GEDCOM file to import into the open one. */
    public static File showImportDialog(Window owner, Path chronicles) {
        return showChronicleDialog(owner, Texts.get("importChronicle.chooseTitle"), chronicles);
    }

    private static File showChronicleDialog(Window owner, String title, Path chronicles) {
        FileChooser chooser = new FileChooser();
        chooser.setTitle(title);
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

    /**
     * Choice of the file of a missing medium: files of the medium's type first, all files as the second filter.
     *
     * @return chosen file, or {@code null} on cancel
     */
    public static File showFindMediaDialog(Window owner, String title, MediaType type) {
        FileChooser chooser = new FileChooser();
        chooser.setTitle(title);
        Set<String> extensions = switch (type) {
            case IMAGE -> MediaType.IMAGE_EXTENSIONS;
            case AUDIO -> MediaType.AUDIO_EXTENSIONS;
            case VIDEO -> MediaType.VIDEO_EXTENSIONS;
        };
        chooser.getExtensionFilters().addAll(
                filter(type == MediaType.IMAGE ? Texts.get("fileChooser.images")
                        : Texts.get(type == MediaType.AUDIO ? "mediaType.audio" : "mediaType.video"), extensions),
                filter(Texts.get("fileChooser.allMedia"), union(MediaType.IMAGE_EXTENSIONS, MediaType.AUDIO_EXTENSIONS,
                        MediaType.VIDEO_EXTENSIONS)));
        File dir = AppSettings.getLastImageDirectory();
        chooser.setInitialDirectory(dir != null ? dir : AppSettings.getLastDirectory());
        File file = chooser.showOpenDialog(owner);
        if (file != null) {
            AppSettings.setLastImageDirectory(file.getParentFile());
        }
        return file;
    }

    /** Choice of a folder to search for missing media files. @return the folder, or {@code null} on cancel */
    public static File showSearchFolderDialog(Window owner) {
        DirectoryChooser chooser = new DirectoryChooser();
        chooser.setTitle(Texts.get("missingMedia.searchFolderTitle"));
        File dir = AppSettings.getLastImageDirectory();
        if (dir != null && dir.isDirectory()) {
            chooser.setInitialDirectory(dir);
        }
        File folder = chooser.showDialog(owner);
        if (folder != null) {
            AppSettings.setLastImageDirectory(folder);
        }
        return folder;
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

    /** Like {@link #showExportDialog}, for a PDF. */
    public static File showPdfDialog(Window owner, File suggestion) {
        return showTargetDialog(owner, Texts.get("pdf.title"), suggestion, PDF, ".pdf");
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
