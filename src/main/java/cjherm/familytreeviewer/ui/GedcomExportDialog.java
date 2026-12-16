package cjherm.familytreeviewer.ui;

import cjherm.familytreeviewer.model.ChronikDocument;
import cjherm.familytreeviewer.model.GedcomExport;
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
 * "Chronik → Exportieren …": family tree as a GEDCOM file (5.5.1) for other programs,
 * optionally with the media in a folder next to it. The open chronik stays unchanged.
 */
final class GedcomExportDialog {

    private GedcomExportDialog() {
    }

    static void show(Window owner, ChronikDocument file) {
        int mediaCount = file.getData().getImages().size();
        String baseName = baseName(file);

        Label info = new Label("Die GEDCOM-Datei (Version 5.5.1) lässt sich in fast allen Programmen für "
                + "Ahnenforschung öffnen. Sie enthält nur den Stammbaum.\n\n"
                + "Nicht übernommen werden markierte Stellen auf Bildern, Porträt-Ausschnitte, Namenstage "
                + "und die Angabe „Keine Geschwister“.");
        info.setWrapText(true);
        CheckBox withMedia = new CheckBox("Bilder, Audio und Videos mitexportieren");
        withMedia.setDisable(mediaCount == 0);
        Label mediaHint = Styles.hint(mediaCount == 0
                ? "Diese Chronik enthält keine Medien."
                : "Die " + Styles.count(mediaCount, "Mediendatei", "Mediendateien") + " werden in einen Ordner "
                        + "„…_Medien“ neben der GEDCOM-Datei kopiert und mit den Personen verknüpft.");
        mediaHint.setWrapText(true);
        VBox content = new VBox(10, info, withMedia, mediaHint);
        content.setPrefWidth(460);

        Dialog<ButtonType> dialog = new Dialog<>();
        dialog.initOwner(owner);
        dialog.setTitle("Als GEDCOM exportieren");
        dialog.setHeaderText("Stammbaum als GEDCOM-Datei exportieren");
        ButtonType export = new ButtonType("Exportieren …", ButtonBar.ButtonData.OK_DONE);
        dialog.getDialogPane().getButtonTypes().addAll(export, Dialogs.cancelButton());
        dialog.getDialogPane().setContent(content);
        if (dialog.showAndWait().orElse(null) != export) {
            return;
        }

        File suggestion = file.getFile().resolveSibling(baseName + ChronikDocument.GEDCOM_EXTENSION).toFile();
        File target = ChronikFileChooser.showExportDialog(owner, suggestion);
        if (target == null) {
            return;
        }
        GedcomExport.Result result;
        try {
            result = file.exportGedcom(target.toPath(), withMedia.isSelected());
        } catch (IOException e) {
            Dialogs.error(owner, "Export fehlgeschlagen",
                    "Die Datei " + target + " konnte nicht geschrieben werden.", e);
            return;
        }

        StringBuilder text = new StringBuilder(target.getAbsolutePath()).append("\n\n")
                .append(Styles.count(result.persons(), "Person", "Personen"));
        if (result.mediaDir() != null) {
            text.append(", ").append(Styles.count(result.mediaFiles(), "Mediendatei", "Mediendateien"))
                    .append(" im Ordner „").append(result.mediaDir().getFileName()).append("“");
        }
        text.append(".");
        ButtonType openFolder = Dialogs.button("Ordner öffnen", ButtonBar.ButtonData.LEFT);
        ButtonType ok = Dialogs.button("OK", ButtonBar.ButtonData.CANCEL_CLOSE);
        ButtonType choice = Dialogs.ask(owner, Alert.AlertType.INFORMATION, "Export abgeschlossen",
                "Als GEDCOM exportiert", text.toString(), openFolder, ok);
        if (choice == openFolder) {
            Browser.openFile(target.getAbsoluteFile().getParentFile().toPath());
        }
    }

    private static String baseName(ChronikDocument file) {
        String name = file.getFile().getFileName().toString();
        int dot = name.lastIndexOf('.');
        return dot > 0 ? name.substring(0, dot) : name;
    }
}
