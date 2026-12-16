package cjherm.familytreeviewer.ui.export;

import cjherm.familytreeviewer.chronicle.ChronicleDocument;
import cjherm.familytreeviewer.chronicle.GedcomExport;
import cjherm.familytreeviewer.log.Log;
import cjherm.familytreeviewer.texts.Texts;
import cjherm.familytreeviewer.ui.common.Browser;
import cjherm.familytreeviewer.ui.common.Dialogs;
import cjherm.familytreeviewer.ui.common.Styles;
import cjherm.familytreeviewer.ui.main.ChronicleFileChooser;
import javafx.scene.control.Alert;
import javafx.scene.control.ButtonBar;
import javafx.scene.control.ButtonType;
import javafx.scene.control.CheckBox;
import javafx.scene.control.Dialog;
import javafx.scene.control.Label;
import javafx.scene.layout.VBox;
import javafx.stage.Window;

import java.io.File;
import java.io.IOException;

/**
 * "Chronicle → Export …": family tree as a GEDCOM file (5.5.1) for other programs,
 * optionally with the media in a folder next to it. The open chronicle stays unchanged.
 */
public final class GedcomExportDialog {

    private GedcomExportDialog() {
    }

    public static void show(Window owner, ChronicleDocument file) {
        int mediaCount = file.getData().getMediaItems().size();
        String baseName = baseName(file);

        Label info = new Label(Texts.get("export.info"));
        info.setWrapText(true);
        CheckBox withMedia = new CheckBox(Texts.get("export.withMedia"));
        withMedia.setDisable(mediaCount == 0);
        Label mediaHint = Styles.hint(mediaCount == 0
                ? Texts.get("export.noMedia")
                : Texts.get("export.mediaHint", Texts.count("count.mediaFiles", mediaCount),
                        Texts.get("export.mediaFolder", "…")));
        mediaHint.setWrapText(true);
        VBox content = new VBox(10, info, withMedia, mediaHint);
        content.setPrefWidth(460);

        Dialog<ButtonType> dialog = new Dialog<>();
        dialog.initOwner(owner);
        dialog.setTitle(Texts.get("export.title"));
        dialog.setHeaderText(Texts.get("export.header"));
        ButtonType export = new ButtonType(Texts.get("export.button"), ButtonBar.ButtonData.OK_DONE);
        dialog.getDialogPane().getButtonTypes().addAll(export, Dialogs.cancelButton());
        dialog.getDialogPane().setContent(content);
        if (dialog.showAndWait().orElse(null) != export) {
            return;
        }

        File suggestion = file.getFile().resolveSibling(baseName + ChronicleDocument.GEDCOM_EXTENSION).toFile();
        File target = ChronicleFileChooser.showExportDialog(owner, suggestion);
        if (target == null) {
            return;
        }
        GedcomExport.Result result;
        long started = System.nanoTime();
        try {
            result = file.exportGedcom(target.toPath(), withMedia.isSelected(), words());
            Log.info("file", "Exported GEDCOM to " + Log.path(target.toPath()) + ": " + result.persons() + " persons, "
                    + (result.mediaDir() == null ? "no media" : result.mediaFiles() + " media files") + ", "
                    + Log.millisSince(started) + " ms");
        } catch (IOException e) {
            Dialogs.error(owner, Texts.get("export.failed"), Texts.get("export.failedText", target), e);
            return;
        }

        String persons = Texts.count("count.persons", result.persons());
        String text = result.mediaDir() == null
                ? Texts.get("export.done", target.getAbsolutePath(), persons)
                : Texts.get("export.doneWithMedia", target.getAbsolutePath(), persons,
                        Texts.count("count.mediaFiles", result.mediaFiles()), result.mediaDir().getFileName());
        ButtonType openFolder = Dialogs.button(Texts.get("export.openFolder"), ButtonBar.ButtonData.LEFT);
        ButtonType ok = Dialogs.button(Texts.get("common.ok"), ButtonBar.ButtonData.CANCEL_CLOSE);
        ButtonType choice = Dialogs.ask(owner, Alert.AlertType.INFORMATION, Texts.get("export.doneTitle"),
                Texts.get("export.doneHeader"), text, openFolder, ok);
        if (choice == openFolder) {
            Browser.openFile(target.getAbsoluteFile().getParentFile().toPath());
        }
    }

    private static String baseName(ChronicleDocument file) {
        String name = file.getFile().getFileName().toString();
        int dot = name.lastIndexOf('.');
        return dot > 0 ? name.substring(0, dot) : name;
    }

    /** The words the export writes into the files, in the current language. */
    public static GedcomExport.Words words() {
        return new GedcomExport.Words(name -> Texts.get("export.mediaFolder", name),
                Texts.get("export.unknownSubmitter"), Texts.get("export.mediumName"));
    }
}
