package cjherm.familytreeviewer.ui.export;

import cjherm.familytreeviewer.chronicle.ChronicleDocument;
import cjherm.familytreeviewer.chronicle.GedcomExport;
import cjherm.familytreeviewer.log.Log;
import cjherm.familytreeviewer.texts.Texts;
import cjherm.familytreeviewer.ui.common.Browser;
import cjherm.familytreeviewer.ui.common.ChronicleFileChooser;
import cjherm.familytreeviewer.ui.common.Dialogs;
import cjherm.familytreeviewer.ui.common.ErrorText;
import cjherm.familytreeviewer.ui.common.ProgressDialog;
import cjherm.familytreeviewer.ui.common.Styles;
import cjherm.familytreeviewer.ui.format.MediaFormat;
import cjherm.familytreeviewer.ui.help.Help;
import javafx.geometry.Insets;
import javafx.scene.control.Alert;
import javafx.scene.control.ButtonBar;
import javafx.scene.control.ButtonType;
import javafx.scene.control.CheckBox;
import javafx.scene.control.Dialog;
import javafx.scene.control.Label;
import javafx.scene.layout.HBox;
import javafx.scene.layout.Priority;
import javafx.scene.layout.Region;
import javafx.scene.layout.VBox;
import javafx.stage.Window;

import java.io.File;
import java.nio.file.Path;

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

        Label info = new Label(Texts.get("export.contents"));
        info.setWrapText(true);
        VBox lost = new VBox(3, Styles.bold(Texts.get("export.lost")));
        if (mediaCount > 0) {
            lost.getChildren().add(bullet("export.lost.media"));
        }
        lost.getChildren().addAll(bullet("export.lost.spots"), bullet("export.lost.portraits"),
                bullet("export.lost.nameDays"), bullet("export.lost.noSiblings"),
                bullet("export.lost.lifeText"), bullet("export.lost.preferences"));
        CheckBox withMedia = new CheckBox(Texts.get("export.withMedia"));
        withMedia.setDisable(mediaCount == 0);
        Label mediaHint = Styles.hint(mediaCount == 0
                ? Texts.get("export.noMedia")
                : Texts.get("export.mediaHint", Texts.count("count.mediaFiles", mediaCount),
                        Texts.get("export.mediaFolder", "…")));
        mediaHint.setWrapText(true);
        VBox content = new VBox(10, info, lost, withMedia, mediaHint);
        content.setPrefWidth(460);

        Dialog<ButtonType> dialog = new Dialog<>();
        dialog.initOwner(owner);
        dialog.setTitle(Texts.get("export.title"));
        dialog.setHeaderText(Texts.get("export.header"));
        Dialogs.bookHeader(dialog, Help.button("export-gedcom"));
        ButtonType export = new ButtonType(Texts.get("export.button"), ButtonBar.ButtonData.OK_DONE);
        dialog.getDialogPane().getButtonTypes().addAll(export, Dialogs.cancelButton());
        dialog.getDialogPane().setContent(content);
        if (dialog.showAndWait().orElse(null) != export) {
            return;
        }

        File suggestion = file.getFile() == null ? new File(baseName + ChronicleDocument.GEDCOM_EXTENSION)
                : file.getFile().resolveSibling(baseName + ChronicleDocument.GEDCOM_EXTENSION).toFile();
        File target;
        GedcomExport.Result result = null;
        do {
            target = ChronicleFileChooser.showExportDialog(owner, suggestion);
            if (target == null) {
                return;
            }
            long started = System.nanoTime();
            try {
                Path path = target.toPath();
                boolean media = withMedia.isSelected();
                GedcomExport.Words words = words();
                // in the background: converting images to JPG may take a while
                result = ProgressDialog.run(owner, Texts.get("export.title"), Texts.get("export.running"),
                        progress -> file.exportGedcom(path, media, words));
                if (result == null) {
                    Log.info("file", "GEDCOM export cancelled");
                    return;
                }
                Log.info("file", "Exported GEDCOM to " + Log.path(target.toPath()) + ": " + result.persons()
                        + " persons, " + (result.mediaDir() == null ? "no media" : result.mediaFiles() + " media files")
                        + ", " + Log.millisSince(started) + " ms");
            } catch (Exception e) {
                // "Choose another place …" opens the file chooser again
                ButtonType otherPlace = Dialogs.button(Texts.get("export.otherPlace"), ButtonBar.ButtonData.OK_DONE);
                if (Dialogs.failure(owner, e, "export.title", Texts.get("export.failedHeader", target.getName()),
                        ErrorText.of(e), otherPlace, Dialogs.closeButton()) != otherPlace) {
                    return;
                }
                suggestion = target;
            }
        } while (result == null);

        String text = Texts.get("export.doneText", target.getName(), target.getAbsoluteFile().getParent());
        if (result.mediaDir() != null) {
            text += "\n" + Texts.get("export.doneMedia", result.mediaDir().getFileName());
        }
        ButtonType openFolder = Dialogs.button(Texts.get("export.openFolder"), ButtonBar.ButtonData.LEFT);
        ButtonType choice = Dialogs.ask(owner, Alert.AlertType.INFORMATION, Texts.get("export.title"),
                Texts.get("export.doneHeader"), text, openFolder, Dialogs.closeButton());
        if (choice == openFolder) {
            Browser.openFile(target.getAbsoluteFile().getParentFile().toPath());
        }
    }

    /** A list item; further lines of a long text start below the text, not below the bullet. */
    private static HBox bullet(String key) {
        Label text = new Label(Texts.get(key));
        text.setWrapText(true);
        HBox.setHgrow(text, Priority.ALWAYS);
        Label symbol = new Label("•");
        symbol.setMinWidth(Region.USE_PREF_SIZE);
        HBox row = new HBox(8, symbol, text);
        row.setPadding(new Insets(0, 0, 0, 6));
        return row;
    }

    static String baseName(ChronicleDocument file) {
        if (file.getFile() == null) {
            return Texts.get("main.untitled");
        }
        String name = file.getFile().getFileName().toString();
        int dot = name.lastIndexOf('.');
        return dot > 0 ? name.substring(0, dot) : name;
    }

    /** The words the export writes into the files, in the current language. */
    public static GedcomExport.Words words() {
        return new GedcomExport.Words(name -> Texts.get("export.mediaFolder", name),
                Texts.get("export.unknownSubmitter"), Texts.get("export.mediumName"), MediaFormat::details);
    }
}
